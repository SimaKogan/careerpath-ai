package dev.careerpath.kb;

/** One retrievable passage of the knowledge base. */
public record Chunk(String id, String professionId, String title, String section, String sectionLabel, String text) {
    /** Text that is indexed: the title and section label boost matches on names. */
    public String indexText() {
        return title + ". " + sectionLabel + ". " + text;
    }
}
