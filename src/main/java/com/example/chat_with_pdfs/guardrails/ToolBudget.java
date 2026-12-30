package com.example.chat_with_pdfs.guardrails;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Caps how many tool calls ONE request may make.
 * start() at the beginning of a request, tryUse() inside every tool, end() in a finally block.
 * (A normal blocking call() runs the tools on the same thread, so a ThreadLocal works.)
 */
public final class ToolBudget
{
    public static final int MAX_CALLS = 5;
    private static final ThreadLocal<AtomicInteger> LEFT = new ThreadLocal<>();

    private ToolBudget() {}

    public static void start()
    {
        LEFT.set(new AtomicInteger(MAX_CALLS));
    }

    public static void end()
    {
        LEFT.remove();
    }

    /** true = the tool may run. No budget set (other endpoints) = allowed. */
    public static boolean tryUse()
    {
        AtomicInteger left = LEFT.get();
        return left == null || left.getAndDecrement() > 0;
    }
}
