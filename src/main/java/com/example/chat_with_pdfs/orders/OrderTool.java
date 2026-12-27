package com.example.chat_with_pdfs.orders;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import com.example.chat_with_pdfs.guardrails.ToolBudget;
import org.springframework.stereotype.Component;

@Component
public class OrderTool
{
    private final OrderService service;

    public OrderTool(OrderService service)
    {
        this.service = service;
    }

    @Tool(description = "Get the order status and delivery estimate ONLY when the user provides a valid 3-digit numeric order ID.")
    String getOrderStatus(@ToolParam(description = "The exact 3-digit numeric order ID provided by the user.") String id)
    {
        if (!ToolBudget.tryUse())
            return "Tool call limit reached for this request. Tell the user you cannot look up more orders right now.";

        if (id == null || !id.matches("\\d{3}")) {
            return "Invalid order ID format. Please ask the user to provide a valid 3-digit order ID.";
        }

        System.out.println("Tool Called with: " + id);
        return service.find(id).map(o -> o.id() + "is" + o.status() + "and arriving in" + o.eta())
                .orElse("No order found with :" + id);
    }
}
