package com.example.chat_with_pdfs.document;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@Service
public class PdfIngestService
{
    private static final int SIZE = 1500;
    private static final int OVERLAP = 150;
    private static final int BATCH = 50;

    private final VectorStore store;
    private final JdbcClient jdbc;

    PdfIngestService(VectorStore store, JdbcClient jdbc)
    {
        this.store = store;
        this.jdbc = jdbc;
    }

    public record IngestResult(String docId, String fileName, int pages, int created, int skipped){}

    public IngestResult ingest(String fileName, byte[] pdfbytes) throws IOException {
        String docId = sha256(pdfbytes).substring(0, 16);
        List<Document> toAdd = new ArrayList<>();
        Set<String> seen = new HashSet<>();                      // duplicates inside this same file
        int skipped = 0;
        int pages = 0;

        try(PDDocument pdf = Loader.loadPDF(pdfbytes))
        {
            pages = pdf.getNumberOfPages();
            PDFTextStripper stripper = new PDFTextStripper();

            for (int page = 1; page <= pages; page++)
            {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String pageText = stripper.getText(pdf).strip();
                if (pageText.isEmpty())
                    continue;                                    // scanned page: nothing to read

                for (String chunk : chunk(pageText))
                {
                    String hash = sha256(chunk.getBytes(StandardCharsets.UTF_8));
                    if (!seen.add(hash) || alreadyStored(docId, hash))
                    {
                        skipped++;                               // same text seen before: skip it
                        continue;
                    }
                    toAdd.add(new Document(chunk, Map.of(
                            "source", fileName,
                            "page", page,
                            "hash", hash,
                            "docId", docId)));
                }
            }
        }

        for (int i = 0; i < toAdd.size(); i += BATCH)            // embeds and stores
            store.add(toAdd.subList(i, Math.min(i + BATCH, toAdd.size()))); // embed the pdf

        return new IngestResult(docId, fileName, pages, toAdd.size(), skipped);
    }

    private boolean alreadyStored(String docId, String hash)
    {
        long n = jdbc.sql("SELECT count(*) FROM vector_store "
                        + "WHERE metadata->>'docId' = :d AND metadata->>'hash' = :h")
                .param("d", docId)
                .param("h", hash)
                .query(Long.class)
                .single();
        return n > 0;
    }

    private static List<String> chunk(String text)
    {
        List<String> out = new ArrayList<>();
        int step = SIZE - OVERLAP;
        for (int start = 0; start < text.length(); start += step)
        {
            out.add(text.substring(start, Math.min(text.length(), start + SIZE)));
            if (start + SIZE >= text.length())
                break;
        }
        return out;
    }

    private static String sha256(byte[] data)
    {
        try
        {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
