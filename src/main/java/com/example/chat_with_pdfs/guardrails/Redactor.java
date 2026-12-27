package com.example.chat_with_pdfs.guardrails;

/** Replaces personal data with placeholders. Use it on EVERYTHING you log. */
public final class Redactor
{
    private Redactor() {}

    public static String redact(String text)
    {
        if (text == null) return null;
        return text
                .replaceAll("[\\w.+-]+@[\\w-]+\\.[\\w.]+", "[EMAIL]")   // something@domain.com
                .replaceAll("\\+?\\d[\\d\\s-]{8,}\\d", "[PHONE]");       // 10+ digits, spaces, dashes
    }
}
