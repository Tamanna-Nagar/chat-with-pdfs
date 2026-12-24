package com.example.chat_with_pdfs.eval;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

@RestController
@RequestMapping("/api/eval")
public class EvalController
{
    private final EvalService eval;

    EvalController(EvalService eval)
    {
        this.eval = eval;
    }

    // POST /api/eval/run?setting=400/40&docId=38033d004a0bad27
    @PostMapping("/run")
    EvalService.EvalResult run(@RequestParam String setting, @RequestParam(required = false) String docId) throws IOException {
        return eval.run(setting, docId);
    }

    // the Angular page reads this: [{"setting":"400/40","hit1":0.8,...}, ...]
    @GetMapping(value = "/latest", produces = MediaType.APPLICATION_JSON_VALUE)
    String latest() throws IOException
    {
        return eval.latest();
    }
}
