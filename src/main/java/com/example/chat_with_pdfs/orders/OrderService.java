package com.example.chat_with_pdfs.orders;

import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;

@Service
public class OrderService
{
    private final Map<String, Order> map = Map.of("101", new Order("101", "Shipped", "2 Days"),
                "102", new Order("102", "Processing", "5 days"),
            "103", new Order("103", "Arriving", "1 day"));

    Optional<Order> find(String id)
    {
        return Optional.ofNullable(map.get(id));
    }
}
