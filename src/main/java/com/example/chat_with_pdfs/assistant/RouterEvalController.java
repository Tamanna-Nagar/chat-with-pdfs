package com.example.chat_with_pdfs.assistant;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("api/assistant")
public class RouterEvalController
{
    private final AssistantService service;

    RouterEvalController(AssistantService service)
    {
        this.service = service;
    }

    record Case(String message, Route expected) {}
    public record Row(String message, Route expected, Route chosen, boolean ok) {}
    public record Report(int total, int correct, double accuracy, List<Row> wrong, List<Row> all) {}

    private static final List<Case> CASES = List.of(
            // DOCS
            new Case("What is the refund period?", Route.DOCS),
            new Case("Can I get a refund after downloading an e-book?", Route.DOCS),
            new Case("When is shipping free?", Route.DOCS),
            new Case("How long does a repair take under warranty?", Route.DOCS),
            new Case("How long do you keep my personal data?", Route.DOCS),
            // ORDER
            new Case("Where is my order 101?", Route.ORDER),
            new Case("What is the status of order 102?", Route.ORDER),
            new Case("Has order 103 shipped yet?", Route.ORDER),
            new Case("When will order 101 arrive?", Route.ORDER),
            new Case("Can you check order 102 for me?", Route.ORDER),
            // CHAT
            new Case("Hi, how are you?", Route.CHAT),
            new Case("Thanks, that helped!", Route.CHAT),
            new Case("What is the capital of France?", Route.CHAT),
            new Case("Tell me a joke.", Route.CHAT),
            new Case("What can you do?", Route.CHAT)
    );

    @PostMapping("/eval")
    Report run()
    {
        List<Row> all = new ArrayList<>();
        for (Case c : CASES)
        {
            Route chosen = service.route(c.message());
            all.add(new Row(c.message(), c.expected(), chosen, chosen == c.expected()));
        }
        List<Row> wrong = all.stream().filter(r -> !r.ok()).toList();
        int correct = all.size() - wrong.size();
        return new Report(all.size(), correct, Math.round(1000.0 * correct / all.size()) / 10.0, wrong, all);
    }
}
