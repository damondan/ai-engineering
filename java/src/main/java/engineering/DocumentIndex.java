package engineering;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

record DocumentIndex(List<Chunk> chunks) {
    // The vector is for ranking. The original text goes into the prompt.
    // Keep the zero-based position for evaluation against the shared manual.
    record Chunk(int index, String text, double[] vector) {}
    record Hit(Chunk chunk, double score) {}

    static DocumentIndex load(Path file, Model model) throws IOException, InterruptedException {
        // DOCUMENT INGESTION AND CHUNKING — Normalize line endings before
        // splitting on blank lines. A wrapped line stays in its paragraph.
        // Changing paragraph boundaries can change the IDs in evaluation.json.
        var paragraphs = Arrays.stream(Files.readString(file).replace("\r\n", "\n")
                .replace('\r', '\n').split("\n\n")).map(String::strip)
                .filter(s -> !s.isEmpty()).toList();
        if (paragraphs.isEmpty()) throw new IOException("Empty document: " + file);
        // EMBEDDINGS — One batch preserves input order. Python keeps parallel
        // chunks[i] and embeddings[i] lists. Here each Chunk pairs them in
        // memory so the same index can serve every question in this run.
        var vectors = model.embed(paragraphs);
        if (vectors.length != paragraphs.size() || vectors[0].length == 0)
            throw new IOException("Expected one nonempty embedding per document chunk.");
        var chunks = new ArrayList<Chunk>();
        for (int i = 0; i < vectors.length; i++)
            chunks.add(new Chunk(i, paragraphs.get(i), vectors[i]));
        System.out.printf("Document loaded: %s%nChunks created: %d%nEmbeddings created: %d%nVector dimensions: %d%n",
                file.getFileName(), chunks.size(), vectors.length, vectors[0].length);
        return new DocumentIndex(List.copyOf(chunks));
    }

    // Exhaustive search on every question. Stable sorting keeps manual order
    // for ties. Top-K always supplies context, even for a memory follow-up.
    List<Chunk> retrieve(double[] query, int k) {
        return chunks.stream().map(c -> new Hit(c, cosine(query, c.vector())))
                .sorted(Comparator.comparingDouble(Hit::score).reversed())
                .limit(k).map(Hit::chunk).toList();
    }

    static double cosine(double[] a, double[] b) {
        // Like cosine_similarity in Python, rank by direction. A higher
        // score means closer alignment, not a probability of correctness.
        if (a.length != b.length) throw new IllegalArgumentException("Vector dimensions differ");
        // Normalizing the dot product measures direction independently of length.
        double dot = 0, aa = 0, bb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            aa += a[i] * a[i];
            bb += b[i] * b[i];
        }
        if (aa == 0 || bb == 0) throw new IllegalArgumentException("Zero vector");
        return dot / (Math.sqrt(aa) * Math.sqrt(bb));
    }
}
