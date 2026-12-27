package com.example.chat_with_pdfs.document;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class DocumentService
{
    private final JdbcClient jdbc;
    private final VectorStore store;

    DocumentService(JdbcClient jdbc, VectorStore store)
    {
        this.jdbc = jdbc;
        this.store = store;
    }

    public record DocumentInfo(String docId, String fileName, int chunks, int pages){}

    public List<DocumentInfo> getAllDocuments()
    {
        return jdbc.sql("""
            SELECT metadata->>'docId' AS doc_id,
                   min(metadata->>'source') AS file_name,
                   count(*) AS chunks,
                   max((metadata->>'page')::int) AS pages
            FROM vector_store
            GROUP BY metadata->>'docId'
            ORDER BY file_name
        """)
                .query((rs, i) -> new DocumentInfo(rs.getString("doc_id"), rs.getString("file_name"), rs.getInt("chunks"), rs.getInt("pages")))
                .list();
    }

    public record docDeleted(String doc_id, int chunks){}
    public docDeleted deleteDocument(String doc_id)
    {
        int deleted =  jdbc.sql("""
                DELETE FROM vector_store WHERE metadata->>'docId' = :d
                """).param("d", doc_id).update();
        if(deleted == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No document with id " + doc_id);

        return new docDeleted(doc_id, deleted);
    }

    public record Retrieval(String context, List<Sources> sources){}

    //Note the sources come from the search, not from the LLM. They are the chunks the model was given, so they're reliable evidence even if the answer is wrong.
    public record Sources(String fileName, int pages, String snippet){}

    public Retrieval askQue(String question, String docId)
    {
        var builder = SearchRequest.builder().query(question).topK(3).similarityThreshold(0.0);

        if(docId != null)
        {
            if (!docId.matches("[0-9a-f]{16}"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid document id");
            builder.filterExpression("docId =='" + docId + "'");
        }
        List<Document> chunks = store.similaritySearch(builder.build());

        String context = chunks.stream()
                .map(d -> "[" + d.getMetadata().get("source") + " p." + d.getMetadata().get("page") +"]" + d.getText())
                .collect(Collectors.joining("\n\n"));

        List<Sources> sources = chunks.stream()
                .map(d -> new Sources(String.valueOf(d.getMetadata().get("source")), toInt(d.getMetadata().get("page")),
                        snippet(d.getText()))).toList();

        return new Retrieval(context, sources);
    }

    private static String snippet(String text)
    {
        String t = text.replaceAll("\\s+", " ").strip();
        return t.length() <= 120 ? t : t.substring(0, 120);
    }
    private static int toInt(Object v)
    {
        if (v instanceof Number n) return n.intValue();
        try { return v == null ? 0 : Integer.parseInt(v.toString()); }
        catch (NumberFormatException e) { return 0; }
    }
}
