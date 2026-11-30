package dev.careerpath;

import dev.careerpath.i18n.Lang;
import dev.careerpath.kb.KnowledgeBase;
import dev.careerpath.llm.AccessTokenProvider;
import dev.careerpath.llm.AnswerGenerator;
import dev.careerpath.llm.ExtractiveGenerator;
import dev.careerpath.llm.FallbackGenerator;
import dev.careerpath.llm.VertexGeminiGenerator;
import dev.careerpath.rag.Analyzer;
import dev.careerpath.rag.HybridIndex;
import dev.careerpath.service.AdvisorService;
import dev.careerpath.service.CatalogService;
import dev.careerpath.service.LangServices;
import dev.careerpath.service.QuizService;
import dev.careerpath.service.RoadmapService;
import dev.careerpath.store.UserStore;
import dev.careerpath.web.HttpApi;

import java.util.EnumMap;
import java.util.Map;

/** Composition root: wires the knowledge bases (ru/en/he), retrievers, generator and HTTP layer together. */
public final class App {
    private final HttpApi api;
    private int port;

    private App(HttpApi api) { this.api = api; }

    public int port() { return port; }
    public void stop() { api.stop(); }

    public static App start(Config config) throws Exception {
        AnswerGenerator extractive = new ExtractiveGenerator();
        AnswerGenerator generator = extractive;
        if (config.vertexEnabled()) {
            generator = new FallbackGenerator(
                new VertexGeminiGenerator(config.vertexBaseUrl(), config.gcpProject(), config.gcpLocation(),
                    config.geminiModel(), new AccessTokenProvider(config.env())),
                extractive);
        }

        Map<Lang, LangServices> services = new EnumMap<>(Lang.class);
        for (Lang lang : Lang.values()) {
            KnowledgeBase kb = KnowledgeBase.loadBundled(lang);
            HybridIndex index = new HybridIndex(kb.chunks(), Analyzer.of(lang));
            services.put(lang, new LangServices(kb, index, new CatalogService(kb, index),
                new AdvisorService(kb, index, generator), new QuizService(kb), new RoadmapService(kb, Analyzer.of(lang))));
        }

        HttpApi api = new HttpApi(config, services, new UserStore(config.dataDir()), generator);
        App app = new App(api);
        app.port = api.start();

        KnowledgeBase en = services.get(Lang.EN).kb();
        System.out.println("CareerPath AI is running on http://localhost:" + app.port);
        System.out.println("  languages:      ru, en, he; " + en.professions().size() + " professions, "
            + en.chunks().size() + " chunks per language");
        System.out.println("  answer mode:    " + generator.mode()
            + (config.vertexEnabled() ? " (" + config.geminiModel() + " @ " + config.gcpLocation() + ")" : " (set GCP_PROJECT to enable Vertex AI)"));
        return app;
    }

    public static void main(String[] args) throws Exception {
        App app = start(Config.fromEnv(System.getenv()));
        Runtime.getRuntime().addShutdownHook(new Thread(app::stop, "shutdown"));
    }
}
