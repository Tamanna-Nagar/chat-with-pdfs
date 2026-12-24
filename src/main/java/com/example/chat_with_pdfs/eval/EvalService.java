package com.example.chat_with_pdfs.eval;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class EvalService
{
    private static final Path REPORT = Path.of("eval_report.jsonl");
    private static final int K = 5;
    private final VectorStore store;

    EvalService(VectorStore store)
    {
        this.store = store;
    }

    public record Question(String text, int page, String keyword) {}
    public record Failure(String question, int expectedPage, List<String> returned) {}
    public record EvalRow(String setting, int questions, double hit1, double hit3, double hit5, double mrr) {}
    public record EvalResult(EvalRow row, List<Failure> failures) {}

    public EvalResult run(String setting, String docId) throws IOException {
        if (!setting.matches("[A-Za-z0-9 /._-]{1,30}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "setting must be 1 to 30 simple characters, e.g. 400/40");
        if (docId != null && !docId.isBlank() && !docId.matches("[0-9a-f]{16}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid document id");

        List<Question> questions = loadQuestions();
        int hit1=0, hit3=0, hit5=0;
        double rrSum=0;
        List<Failure> failures = new ArrayList<>();

        for(Question q : questions)
        {
            var builder = SearchRequest.builder()
                    .query(q.text())
                    .topK(K)
                    .similarityThreshold(0.0);

            if (docId != null && !docId.isBlank())
                builder.filterExpression("docId == '" + docId + "'");

            List<Document> results = store.similaritySearch(builder.build());

            int rank=0;
            for (int i = 0; i < results.size(); i++)
            {
                if (isHit(results.get(i), q))
                {
                    rank = i + 1;
                    break;
                }
            }
            if (rank > 0)
            {
                if (rank <= 1) hit1++;
                if (rank <= 3) hit3++;
                hit5++;                                 // rank is at most K = 5
                rrSum += 1.0 / rank;
            }
            else
            {
                failures.add(new Failure(q.text(), q.page(),
                        results.stream()
                                .map(d -> "p." + d.getMetadata().get("page") + ": " + preview(d.getText()))
                                .toList()));
            }
        }
        int n = questions.size();
        EvalRow row = new EvalRow(setting, n, (double) hit1 / n, (double) hit3 / n, (double) hit5 / n, rrSum / n);
        save(row);
        return new EvalResult(row, failures);
    }

    // a hit = the chunk is from the expected page AND contains the expected keyword
    private boolean isHit(Document d, Question q)
    {
        return toInt(d.getMetadata().get("page")) == q.page()
                && normalize(d.getText()).contains(normalize(q.keyword()));
    }

    private static String normalize(String s)
    {
        return s.toLowerCase().replaceAll("\\s+", " ").strip();
    }

    private static String preview(String text)
    {
        String t = text.replaceAll("\\s+", " ").strip();
        return t.length() <= 80 ? t : t.substring(0, 80);
    }

    private static int toInt(Object v)
    {
        if (v instanceof Number n) return n.intValue();
        try { return v == null ? -1 : Integer.parseInt(v.toString()); }
        catch (NumberFormatException e) { return -1; }
    }

    // ---------- read the questions file ----------
    private List<Question> loadQuestions() throws IOException
    {
        String content;
        try (var in = new ClassPathResource("eval/questions.txt").getInputStream())
        {
            content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<Question> list = new ArrayList<>();
        for (String line : content.split("\\R"))
        {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = line.split("\\|");
            if (p.length != 3) continue;
            list.add(new Question(p[0].strip(), Integer.parseInt(p[1].strip()), p[2].strip()));
        }
        return list;
    }

    // ---------- save and read the report ----------
    private synchronized void save(EvalRow r) throws IOException
    {
        List<String> lines = Files.exists(REPORT) ? new ArrayList<>(Files.readAllLines(REPORT)) : new ArrayList<>();
        String key = "\"setting\":\"" + r.setting() + "\"";
        lines.removeIf(l -> l.contains(key));           // re-running a setting replaces its row
        lines.add(String.format(Locale.ROOT,
                "{\"setting\":\"%s\",\"hit1\":%.4f,\"hit3\":%.4f,\"hit5\":%.4f,\"mrr\":%.4f}",
                r.setting(), r.hit1(), r.hit3(), r.hit5(), r.mrr()));
        Files.write(REPORT, lines);
    }

    public String latest() throws IOException
    {
        if (!Files.exists(REPORT)) return "[]";
        List<String> lines = Files.readAllLines(REPORT).stream().filter(l -> !l.isBlank()).toList();
        return "[" + String.join(",", lines) + "]";
    }
}
