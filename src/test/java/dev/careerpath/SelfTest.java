package dev.careerpath;

import com.sun.net.httpserver.HttpServer;
import dev.careerpath.kb.KnowledgeBase;
import dev.careerpath.llm.AccessTokenProvider;
import dev.careerpath.llm.Answer;
import dev.careerpath.llm.ExtractiveGenerator;
import dev.careerpath.llm.FallbackGenerator;
import dev.careerpath.llm.Turn;
import dev.careerpath.llm.VertexGeminiGenerator;
import dev.careerpath.rag.HybridIndex;
import dev.careerpath.rag.Hit;
import dev.careerpath.rag.SearchResult;
import dev.careerpath.rag.Analyzer;
import dev.careerpath.i18n.Lang;
import dev.careerpath.llm.GenLocale;
import dev.careerpath.service.AdvisorService;
import dev.careerpath.service.QuizService;
import dev.careerpath.service.RoadmapService;
import dev.careerpath.util.Json;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Dependency-free test suite (no JUnit needed, so it runs offline): `scripts/test.sh`.
 * Exits with a non-zero status if any check fails.
 */
public final class SelfTest {
    private static int passed = 0, failed = 0;

    interface Body { void run() throws Exception; }

    static void test(String name, Body b) {
        try {
            b.run();
            passed++;
            System.out.println("  ok    " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("  FAIL  " + name + " -> " + t);
        }
    }

    static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    static void eq(Object expected, Object actual, String msg) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(msg + " (expected " + expected + ", got " + actual + ")");
        }
    }

    public static void main(String[] args) throws Exception {
        KnowledgeBase kb = KnowledgeBase.loadBundled(Lang.RU);
        Analyzer ru = Analyzer.of(Lang.RU);
        HybridIndex index = new HybridIndex(kb.chunks(), ru);
        GenLocale loc = GenLocale.from(ru, Json.map(kb.meta(), "advisor"));

        System.out.println("Json");
        test("round trip with unicode, escapes and nesting", () -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("s", "Привет \"мир\"\n\t\\ 😀");
            m.put("n", 3.5);
            m.put("i", 7);
            m.put("l", List.of(1, "a", true));
            m.put("z", null);
            Map<String, Object> back = Json.parseObject(Json.write(m));
            eq("Привет \"мир\"\n\t\\ 😀", back.get("s"), "string");
            eq(3.5, back.get("n"), "double");
            eq(7.0, back.get("i"), "int");
            eq(3, ((List<?>) back.get("l")).size(), "list size");
            check(back.containsKey("z") && back.get("z") == null, "null kept");
        });
        test("parses \\u escapes", () -> eq("é", Json.parse("\"\\u00e9\""), "unicode escape"));
        test("rejects malformed input", () -> {
            for (String bad : new String[]{"{", "{\"a\":}", "[1,]", "tru", "\"abc", "{\"a\":1} x", ""}) {
                try { Json.parse(bad); throw new AssertionError("accepted: " + bad); }
                catch (Json.JsonException expected) { /* ok */ }
            }
        });
        test("rejects excessive nesting", () -> {
            try { Json.parse("[".repeat(200) + "]".repeat(200)); throw new AssertionError("accepted"); }
            catch (Json.JsonException expected) { /* ok */ }
        });
        test("serialises records", () -> {
            record P(String a, int b) {}
            eq("{\"a\":\"x\",\"b\":2}", Json.write(new P("x", 2)), "record json");
        });

        System.out.println("Analyzers");
        test("stems Russian word forms to the same token", () -> {
            eq(ru.tokens("электрик").get(0), ru.tokens("электрики").get(0), "электрик/электрики");
            eq(ru.tokens("навыки").get(0), ru.tokens("навыков").get(0), "навыки/навыков");
        });
        test("folds ИИ / искусственный интеллект / нейросети to one token", () -> {
            eq(List.of("ai"), ru.tokens("ИИ"), "ИИ");
            eq(List.of("ai"), ru.tokens("искусственный интеллект"), "искусственный интеллект");
            eq(List.of("ai"), ru.tokens("нейросети"), "нейросети");
        });
        test("removes stop words", () -> check(ru.tokens("что это такое для меня").isEmpty(), "stop words remain"));

        test("Hebrew: inflections, prefixes and final letters fold to one token", () -> {
            Analyzer he = Analyzer.of(Lang.HE);
            eq(he.tokens("מהנדס"), he.tokens("מהנדסים"), "מהנדס/מהנדסים");
            eq(he.tokens("כישורים"), he.tokens("הכישורים"), "כישורים/הכישורים");
            eq(List.of("ai"), he.tokens("בינה מלאכותית"), "בינה מלאכותית");
            eq(he.tokens("שכר"), he.tokens("משכורת"), "שכר/משכורת");
            eq(he.tokens("צ׳אטבוט"), he.tokens("צ'אטבוט"), "geresh variants");
        });
        test("English: AI, salary and plural folding", () -> {
            Analyzer en = Analyzer.of(Lang.EN);
            eq(List.of("ai"), en.tokens("artificial intelligence"), "AI");
            eq(en.tokens("salary"), en.tokens("how much do they earn"), "income alias");
            eq(en.tokens("engineer"), en.tokens("engineers"), "plural");
            check(en.tokens("what is the").isEmpty(), "stop words");
        });

        System.out.println("Knowledge base");
        test("ru, en and he are structurally identical", () -> {
            KnowledgeBase en = KnowledgeBase.loadBundled(Lang.EN), he = KnowledgeBase.loadBundled(Lang.HE);
            for (KnowledgeBase other : List.of(en, he)) {
                eq(kb.professions().size(), other.professions().size(), "profession count");
                eq(kb.chunks().size(), other.chunks().size(), "chunk count");
                for (int i = 0; i < kb.professions().size(); i++) {
                    var a = kb.professions().get(i); var b = other.professions().get(i);
                    eq(a.id(), b.id(), "order");
                    eq(a.skills().size(), b.skills().size(), a.id() + " skills");
                    eq(a.path().size(), b.path().size(), a.id() + " path");
                    for (int s = 0; s < a.path().size(); s++) {
                        eq(a.path().get(s).covers().size(), b.path().get(s).covers().size(), a.id() + " covers");
                        eq(a.path().get(s).weeks(), b.path().get(s).weeks(), a.id() + " weeks");
                        for (String c : b.path().get(s).covers()) check(b.skills().contains(c), a.id() + " cover is a skill");
                    }
                    check(!b.title().isBlank() && !b.summary().isBlank(), a.id() + " text");
                }
                eq(12, Json.list(Json.map(other.meta(), "quiz"), "questions").size(), "quiz questions");
            }
            check(he.professions().get(0).title().chars().anyMatch(c -> c >= 0x05D0 && c <= 0x05EA), "Hebrew title");
            check(en.professions().get(0).title().chars().allMatch(c -> c < 0x0400), "English title");
        });
        test("all professions have 6-dim vectors and valid categories", () -> {
            check(kb.professions().size() >= 20, "expected at least 20 professions");
            for (var p : kb.professions()) {
                eq(6, p.riasec().size(), p.id() + " riasec");
                check(List.of("old", "stable", "new").contains(p.category()), p.id() + " category");
                check(p.automationRisk() >= 0 && p.automationRisk() <= 100, p.id() + " risk");
                check(!p.path().isEmpty(), p.id() + " has path");
            }
        });
        test("every chunk has text", () -> {
            for (var c : kb.chunks()) check(!c.text().isBlank(), c.id());
        });

        System.out.println("Retrieval");
        test("'электрик' query ranks an electrician chunk first", () ->
            eq("electrician", index.search("Что делает электрик?", 5).hits().get(0).chunk().professionId(), "top"));
        test("'ИИ-инженер навыки' finds the AI engineer", () ->
            eq("ai-engineer", index.search("Какие навыки нужны ИИ-инженеру?", 5).hits().get(0).chunk().professionId(), "top"));
        test("tolerates typos (char n-grams)", () -> {
            var hits = index.search("кибербезопастность защита", 5).hits();
            check(hits.stream().anyMatch(h -> h.chunk().professionId().equals("cybersecurity")), "typo query missed");
        });
        test("salary question maps to facts chunk with income", () -> {
            var hits = index.search("зарплата дата-аналитика", 5).hits();
            eq("data-analyst", hits.get(0).chunk().professionId(), "top");
        });
        test("off-topic query has low coverage", () -> {
            SearchResult r = index.search("какая завтра погода в Париже", 5);
            check(r.coverage() < AdvisorService.MIN_COVERAGE, "coverage " + r.coverage());
        });

        test("English retrieval", () -> {
            KnowledgeBase en = KnowledgeBase.loadBundled(Lang.EN);
            HybridIndex ei = new HybridIndex(en.chunks(), Analyzer.of(Lang.EN));
            eq("ai-engineer", ei.search("What skills does an AI engineer need?", 5).hits().get(0).chunk().professionId(), "AI engineer");
            eq("cashier", ei.search("Why is the cashier job disappearing?", 5).hits().get(0).chunk().professionId(), "cashier");
            eq("data-analyst", ei.search("how much do data analysts earn", 5).hits().get(0).chunk().professionId(), "salary");
            eq("electrician", ei.search("what does an electrician do", 5).hits().get(0).chunk().professionId(), "electrician");
            check(ei.search("cyber securty protection", 5).hits().stream().anyMatch(h -> h.chunk().professionId().equals("cybersecurity")), "typo");
            check(ei.search("what is the weather in Paris tomorrow", 5).coverage() < AdvisorService.MIN_COVERAGE, "off-topic");
        });
        test("Hebrew retrieval", () -> {
            KnowledgeBase he = KnowledgeBase.loadBundled(Lang.HE);
            HybridIndex hi = new HybridIndex(he.chunks(), Analyzer.of(Lang.HE));
            eq("ai-engineer", hi.search("אילו כישורים נדרשים למהנדס בינה מלאכותית?", 5).hits().get(0).chunk().professionId(), "AI engineer");
            eq("electrician", hi.search("מה עושה חשמלאי?", 5).hits().get(0).chunk().professionId(), "electrician");
            eq("data-analyst", hi.search("כמה מרוויח אנליסט נתונים", 5).hits().get(0).chunk().professionId(), "salary");
            eq("cashier", hi.search("למה המקצוע של קופאי נעלם", 5).hits().get(0).chunk().professionId(), "cashier");
            check(hi.search("מה מזג האוויר מחר בפריז", 5).coverage() < AdvisorService.MIN_COVERAGE, "off-topic");
        });

        test("IT and mathematics professions are in the catalog with icon keys, not emoji", () -> {
            eq(42, kb.professions().size(), "profession count");
            for (String id : List.of("data-scientist", "ml-engineer", "quant-analyst", "actuary", "cryptographer", "quantum-software", "manual-tester")) {
                var p = kb.professions().stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow(() -> new AssertionError("missing " + id));
                eq(id, p.icon(), id + " icon key");
            }
            for (var p : kb.professions()) check(p.icon().chars().allMatch(c -> c < 128), p.id() + " icon must be an ASCII key");
        });
        test("new professions are found by title and by question in every language", () -> {
            for (Lang l : Lang.values()) {
                KnowledgeBase k = KnowledgeBase.loadBundled(l);
                HybridIndex hx = new HybridIndex(k.chunks(), Analyzer.of(l));
                for (var p : k.professions())
                    eq(p.id(), hx.search(p.title(), 5).hits().get(0).chunk().professionId(), l + " title " + p.id());
            }
            KnowledgeBase en = KnowledgeBase.loadBundled(Lang.EN);
            HybridIndex ei = new HybridIndex(en.chunks(), Analyzer.of(Lang.EN));
            eq("actuary", ei.search("what does an actuary do", 5).hits().get(0).chunk().professionId(), "actuary");
            eq("cryptographer", ei.search("cryptography number theory career", 5).hits().get(0).chunk().professionId(), "crypto");
            eq("quant-analyst", ei.search("how much do quants earn", 5).hits().get(0).chunk().professionId(), "quant salary");
            eq("ai-engineer", ei.search("What skills does an AI engineer need?", 5).hits().get(0).chunk().professionId(), "AI engineer still first");
        });

        System.out.println("Advisor");
        test("guard message and sources are localized per language", () -> {
            Map<Lang, String> seen = new java.util.EnumMap<>(Lang.class);
            String[] offTopic = {"какая завтра погода в Париже", "what is the weather in Paris tomorrow", "מה מזג האוויר מחר בפריז"};
            for (Lang l : Lang.values()) {
                KnowledgeBase k = KnowledgeBase.loadBundled(l);
                AdvisorService a = new AdvisorService(k, new HybridIndex(k.chunks(), Analyzer.of(l)), new ExtractiveGenerator());
                var r = a.ask(offTopic[l.ordinal()], List.of());
                eq("guard", r.get("mode"), l + " mode");
                seen.put(l, (String) r.get("answer"));
            }
            check(new java.util.HashSet<>(seen.values()).size() == 3, "three different messages");
            check(seen.get(Lang.HE).chars().anyMatch(c -> c >= 0x05D0 && c <= 0x05EA), "Hebrew message");
        });
        AdvisorService advisor = new AdvisorService(kb, index, new ExtractiveGenerator());
        test("answers with cited sources", () -> {
            var r = advisor.ask("Почему профессия кассира исчезает?", List.of());
            check(((String) r.get("answer")).contains("[1]") || ((String) r.get("answer")).contains("[2]"), "no citation");
            check(!((List<?>) r.get("sources")).isEmpty(), "no sources");
            eq("extractive", r.get("mode"), "mode");
        });
        test("off-topic question is refused without sources", () -> {
            var r = advisor.ask("Какая завтра погода в Париже?", List.of());
            eq("guard", r.get("mode"), "mode");
            check(((List<?>) r.get("sources")).isEmpty(), "sources should be empty");
        });
        test("short follow-up inherits context from history", () -> {
            var hist = List.of(new Turn("user", "Расскажи про электрика"), new Turn("assistant", "..."));
            var r = advisor.ask("а перспективы?", hist);
            var first = (Map<?, ?>) ((List<?>) r.get("sources")).get(0);
            eq("electrician", first.get("professionId"), "follow-up top source");
        });
        test("rejects empty and oversized questions", () -> {
            for (String q : new String[]{"  ", "x".repeat(501)}) {
                try { advisor.ask(q, List.of()); throw new AssertionError("accepted"); }
                catch (dev.careerpath.web.ApiException e) { eq(400, e.status(), "status"); }
            }
        });

        System.out.println("Quiz");
        QuizService quiz = new QuizService(kb);
        test("hands-on profile matches technical trades", () -> {
            Map<String, Object> a = answers(5, 3, 1, 1, 2, 3, 5, 3, 1, 1, 2, 3);
            var res = quiz.score(a, true);
            var top = ((Map<?, ?>) ((List<?>) res.get("matches")).get(0)).get("id");
            check(List.of("electrician", "robotics-tech", "drone-operator", "green-energy").contains(top), "top was " + top);
        });
        test("social profile matches helping professions", () -> {
            Map<String, Object> a = answers(1, 2, 3, 5, 2, 2, 1, 2, 3, 5, 2, 2);
            var res = quiz.score(a, true);
            var top = ((Map<?, ?>) ((List<?>) res.get("matches")).get(0)).get("id");
            check(List.of("psychologist", "nurse", "teacher", "doctor").contains(top), "top was " + top);
        });
        test("excludes declining professions by default, includes on request", () -> {
            Map<String, Object> a = answers(1, 1, 1, 1, 1, 5, 1, 1, 1, 1, 1, 5);
            for (var m : (List<?>) quiz.score(a, true).get("matches")) check(!"old".equals(((Map<?, ?>) m).get("category")), "old leaked");
            boolean anyOld = false;
            for (var m : (List<?>) quiz.score(a, false).get("matches")) anyOld |= "old".equals(((Map<?, ?>) m).get("category"));
            check(anyOld, "old professions expected when not excluded");
        });
        test("validates answers", () -> {
            Map<String, Object> a = answers(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1);
            a.put("q3", 9.0);
            try { quiz.score(a, true); throw new AssertionError("accepted 9"); }
            catch (dev.careerpath.web.ApiException e) { eq(400, e.status(), "status"); }
            a.remove("q3");
            try { quiz.score(a, true); throw new AssertionError("accepted missing"); }
            catch (dev.careerpath.web.ApiException e) { eq(400, e.status(), "status"); }
        });

        System.out.println("Roadmap");
        RoadmapService roadmap = new RoadmapService(kb, ru);
        test("known skills raise readiness and shorten the plan", () -> {
            var none = roadmap.build("data-analyst", List.of(), 10);
            var some = roadmap.build("data-analyst", List.of("SQL", "Python и pandas"), 10);
            check((int) some.get("readiness") > (int) none.get("readiness"), "readiness");
            check((int) some.get("remainingWeeks") < (int) none.get("remainingWeeks"), "weeks");
        });
        test("more hours per week shortens the estimate", () -> {
            int slow = (int) roadmap.build("ai-engineer", List.of(), 5).get("remainingWeeks");
            int fast = (int) roadmap.build("ai-engineer", List.of(), 20).get("remainingWeeks");
            check(fast < slow, fast + " vs " + slow);
        });
        test("rejects bad input", () -> {
            try { roadmap.build("nope", List.of(), 10); throw new AssertionError("accepted"); }
            catch (dev.careerpath.web.ApiException e) { eq(404, e.status(), "status"); }
            try { roadmap.build("cashier", List.of(), 0); throw new AssertionError("accepted"); }
            catch (dev.careerpath.web.ApiException e) { eq(400, e.status(), "status"); }
        });

        System.out.println("Vertex AI client (against a local mock server)");
        AtomicReference<String> seenPath = new AtomicReference<>();
        AtomicReference<String> seenAuth = new AtomicReference<>();
        AtomicReference<String> seenBody = new AtomicReference<>();
        int[] mockStatus = {200};
        HttpServer mock = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mock.createContext("/", ex -> {
            seenPath.set(ex.getRequestURI().getPath());
            seenAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
            seenBody.set(new String(ex.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            String resp = mockStatus[0] == 200
                ? "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Ответ модели [1]\"}]},\"finishReason\":\"STOP\"}]}"
                : "{\"error\":{\"message\":\"boom\"}}";
            byte[] b = resp.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            ex.sendResponseHeaders(mockStatus[0], b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        mock.start();
        String base = "http://127.0.0.1:" + mock.getAddress().getPort();
        AccessTokenProvider tok = new AccessTokenProvider(Map.of("VERTEX_ACCESS_TOKEN", "test-token"));
        var vertex = new VertexGeminiGenerator(base, "my-proj", "europe-west1", "gemini-test", tok);
        List<Hit> ctx = index.search("навыки ИИ-инженера", 3).hits();

        test("sends a well-formed generateContent request", () -> {
            Answer a = vertex.generate("Какие навыки нужны?", ctx, List.of(new Turn("user", "привет"), new Turn("assistant", "здравствуйте")), loc);
            eq("Ответ модели [1]", a.text(), "text");
            eq("vertex-ai", a.mode(), "mode");
            eq("/v1/projects/my-proj/locations/europe-west1/publishers/google/models/gemini-test:generateContent", seenPath.get(), "path");
            eq("Bearer test-token", seenAuth.get(), "auth");
            Map<String, Object> req = Json.parseObject(seenBody.get());
            check(req.containsKey("systemInstruction"), "systemInstruction");
            List<Object> contents = Json.list(req, "contents");
            eq(3, contents.size(), "contents");
            eq("user", ((Map<?, ?>) contents.get(0)).get("role"), "role 0");
            eq("model", ((Map<?, ?>) contents.get(1)).get("role"), "role 1");
            String last = seenBody.get();
            check(last.contains("Контекст:") && last.contains("[1]") && last.contains("Какие навыки нужны?"), "prompt has context and question");
        });
        test("FallbackGenerator degrades to extractive when Vertex returns 500", () -> {
            mockStatus[0] = 500;
            try {
                Answer a = new FallbackGenerator(vertex, new ExtractiveGenerator()).generate("Какие навыки нужны ИИ-инженеру?", ctx, List.of(), loc);
                eq("extractive-fallback", a.mode(), "mode");
                check(a.warning() != null, "warning expected");
                check(a.text().contains("[1]"), "fallback answer should cite sources");
            } finally {
                mockStatus[0] = 200;
            }
        });
        mock.stop(0);

        System.out.println("HTTP API (real server on a random port)");
        Path tmp = Files.createTempDirectory("careerpath-test");
        Config cfg = Config.fromEnv(Map.of("PORT", "0", "DATA_DIR", tmp.toString()));
        App app = App.start(cfg);
        String url = "http://127.0.0.1:" + app.port();
        HttpClient http = HttpClient.newHttpClient();
        String cid = "test-client-12345";

        test("GET /api/health", () -> {
            var r = send(http, "GET", url + "/api/health", null, null);
            eq(200, r.statusCode(), "status");
            eq("ok", Json.parseObject(r.body()).get("status"), "status field");
        });
        test("content language follows X-Lang and ?lang=, defaulting to English", () -> {
            String he = sendLang(http, "he", "GET", url + "/api/professions/doctor", null, null).body();
            check(he.contains("רופא/ה"), "Hebrew title");
            String en = sendLang(http, "en", "GET", url + "/api/professions/doctor", null, null).body();
            check(en.contains("\"title\":\"Doctor") || en.contains("Physician"), "English title");
            String q = sendLang(http, null, "GET", url + "/api/professions/doctor?lang=he", null, null).body();
            check(q.contains("רופא/ה"), "query param");
            String def = sendLang(http, null, "GET", url + "/api/professions/doctor", null, null).body();
            eq(en, def, "default is English");
            String bogus = sendLang(http, "xx", "GET", url + "/api/professions/doctor", null, null).body();
            eq(en, bogus, "unknown language falls back");
            var qs = Json.list(Json.parseObject(sendLang(http, "he", "GET", url + "/api/quiz/questions", null, null).body()), "questions");
            check(((String) ((Map<?, ?>) qs.get(0)).get("text")).chars().anyMatch(c -> c >= 0x05D0 && c <= 0x05EA), "Hebrew quiz");
            var adv = Json.parseObject(sendLang(http, "he", "POST", url + "/api/advisor", "{\"question\":\"מה עושה חשמלאי?\"}", null).body());
            eq("electrician", ((Map<?, ?>) Json.list(adv, "sources").get(0)).get("professionId"), "Hebrew advisor");
        });
        test("GET /api/professions filters, searches and sorts", () -> {
            var all = Json.list(Json.parseObject(send(http, "GET", url + "/api/professions", null, null).body()), "items");
            eq(kb.professions().size(), all.size(), "all");
            var stable = Json.list(Json.parseObject(send(http, "GET", url + "/api/professions?category=stable", null, null).body()), "items");
            check(stable.size() > 0 && stable.size() < all.size(), "category filter");
            var found = Json.list(Json.parseObject(send(http, "GET", url + "/api/professions?q=" + enc("безопасность"), null, null).body()), "items");
            eq("cybersecurity", ((Map<?, ?>) found.get(0)).get("id"), "search top");
            var sorted = Json.list(Json.parseObject(send(http, "GET", url + "/api/professions?sort=risk", null, null).body()), "items");
            check(((Number) ((Map<?, ?>) sorted.get(0)).get("automationRisk")).intValue()
                <= ((Number) ((Map<?, ?>) sorted.get(sorted.size() - 1)).get("automationRisk")).intValue(), "sorted by risk");
        });
        test("GET /api/professions/{id} and 404", () -> {
            var ok = send(http, "GET", url + "/api/professions/doctor", null, null);
            eq(200, ok.statusCode(), "doctor");
            eq(3, Json.list(Json.parseObject(ok.body()), "related").size(), "related");
            eq(404, send(http, "GET", url + "/api/professions/nope", null, null).statusCode(), "unknown id");
            eq(404, send(http, "GET", url + "/api/unknown", null, null).statusCode(), "unknown route");
            eq(405, send(http, "DELETE", url + "/api/health", null, null).statusCode(), "wrong method");
        });
        test("POST /api/advisor works and validates input", () -> {
            var r = send(http, "POST", url + "/api/advisor", "{\"question\":\"Какие навыки нужны ИИ-инженеру?\"}", null);
            eq(200, r.statusCode(), "status");
            check(!Json.list(Json.parseObject(r.body()), "sources").isEmpty(), "sources");
            eq(400, send(http, "POST", url + "/api/advisor", "{bad json", null).statusCode(), "bad json");
            eq(400, send(http, "POST", url + "/api/advisor", "{\"question\":5}", null).statusCode(), "wrong type");
            eq(400, send(http, "POST", url + "/api/advisor", "{\"question\":\"x\",\"history\":[{\"role\":\"system\",\"text\":\"y\"}]}", null).statusCode(), "bad role");
        });
        test("oversized body is rejected", () ->
            eq(413, send(http, "POST", url + "/api/advisor", "{\"question\":\"" + "a".repeat(70_000) + "\"}", null).statusCode(), "413"));
        test("advisor is rate limited after 20 calls per minute", () -> {
            int limited = 0;
            for (int i = 0; i < 25; i++) {
                if (send(http, "POST", url + "/api/advisor", "{\"question\":\"электрик\"}", null).statusCode() == 429) limited++;
            }
            check(limited > 0, "expected at least one 429");
        });
        test("quiz endpoints score and persist history", () -> {
            var qs = Json.list(Json.parseObject(send(http, "GET", url + "/api/quiz/questions", null, null).body()), "questions");
            eq(12, qs.size(), "questions");
            String body = "{\"save\":true,\"answers\":" + Json.write(answers(5, 3, 1, 1, 2, 3, 5, 3, 1, 1, 2, 3)) + "}";
            var r = send(http, "POST", url + "/api/quiz/score", body, cid);
            eq(200, r.statusCode(), "score");
            var hist = send(http, "GET", url + "/api/quiz/history", null, cid);
            eq(1, Json.list(Json.parseObject(hist.body()), "items").size(), "history");
            eq(400, send(http, "GET", url + "/api/quiz/history", null, null).statusCode(), "needs client id");
        });
        test("saved professions: add, list, dedupe, remove", () -> {
            eq(200, send(http, "PUT", url + "/api/saved/doctor", "{}", cid).statusCode(), "put 1");
            eq(200, send(http, "PUT", url + "/api/saved/doctor", "{}", cid).statusCode(), "put dup");
            eq(200, send(http, "PUT", url + "/api/saved/nurse", "{}", cid).statusCode(), "put 2");
            eq(404, send(http, "PUT", url + "/api/saved/nope", "{}", cid).statusCode(), "unknown");
            var list = Json.list(Json.parseObject(send(http, "GET", url + "/api/saved", null, cid).body()), "items");
            eq(2, list.size(), "two saved");
            send(http, "DELETE", url + "/api/saved/doctor", null, cid);
            eq(1, Json.list(Json.parseObject(send(http, "GET", url + "/api/saved", null, cid).body()), "items").size(), "after delete");
            eq(400, send(http, "GET", url + "/api/saved", null, "bad id!").statusCode(), "invalid client id");
        });
        test("data survives a restart (file store)", () -> {
            var store = new dev.careerpath.store.UserStore(tmp);
            eq(List.of("nurse"), store.saved(cid), "reloaded saved");
        });
        test("POST /api/compare and /api/roadmap", () -> {
            var c = send(http, "POST", url + "/api/compare", "{\"ids\":[\"doctor\",\"nurse\"]}", null);
            eq(200, c.statusCode(), "compare");
            eq(400, send(http, "POST", url + "/api/compare", "{\"ids\":[\"doctor\"]}", null).statusCode(), "too few");
            var r = send(http, "POST", url + "/api/roadmap", "{\"professionId\":\"data-analyst\",\"skills\":[\"SQL\"],\"hoursPerWeek\":8}", null);
            eq(200, r.statusCode(), "roadmap");
            check(((Number) Json.parseObject(r.body()).get("readiness")).intValue() > 0, "readiness");
        });
        test("security headers and path traversal protection", () -> {
            var r = send(http, "GET", url + "/api/health", null, null);
            eq("nosniff", r.headers().firstValue("X-Content-Type-Options").orElse(""), "nosniff");
            var t = send(http, "GET", url + "/..%2f..%2fetc/passwd", null, null);
            check(t.statusCode() == 404 || t.statusCode() == 400, "traversal blocked, got " + t.statusCode());
        });
        test("serves the frontend (index.html) for the SPA root", () -> {
            var r = send(http, "GET", url + "/", null, null);
            if (r.statusCode() == 200) check(r.body().contains("<div id=\"root\">"), "index has root div");
            else System.out.println("        (frontend not built yet: skipped)");
        });
        app.stop();

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static Map<String, Object> answers(int... v) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < v.length; i++) m.put("q" + (i + 1), (double) v[i]);
        return m;
    }

    private static String enc(String s) { return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8); }

    private static HttpResponse<String> send(HttpClient http, String method, String url, String body, String clientId) throws Exception {
        return sendLang(http, "ru", method, url, body, clientId);
    }

    private static HttpResponse<String> sendLang(HttpClient http, String lang, String method, String url, String body, String clientId) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url));
        if (lang != null) b.header("X-Lang", lang);
        if (clientId != null) b.header("X-Client-Id", clientId);
        if (body != null) b.header("Content-Type", "application/json");
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }
}
