package com.example.assistant.tool;

import com.example.assistant.domain.Order;
import com.example.assistant.domain.OrderLookup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/** Model-facing adapter. Always returns a result, never throws to the model. */
public class OrderStatusTool {
    private static final Logger log = LoggerFactory.getLogger(OrderStatusTool.class);

    public record Result(String orderId, String status, String estimatedDeliveryDate, String error) {
    }

    private final OrderLookup orders;

    public OrderStatusTool(OrderLookup orders) {
        this.orders = orders;
    }

    @Tool(name = "getOrderStatus", description = "Get the status and estimated delivery date of one order. "
            + "Use only when the user asks about a specific order id.")
    public Result getOrderStatus(@ToolParam(description = "Order id, for example ORD-1001") String orderId) {
        if (!orders.isValidId(orderId)) {
            return outcome(new Result(null, null, null, "INVALID_ORDER_ID"));
        }
        return outcome(orders.find(orderId)
                .map(OrderStatusTool::found)
                .orElseGet(() -> new Result(orderId, null, null, "ORDER_NOT_FOUND")));
    }

    private static Result found(Order order) {
        return new Result(order.orderId(), order.status().name(), order.estimatedDeliveryDate().toString(), null);
    }

    private static Result outcome(Result result) {
        log.info("tool=getOrderStatus outcome={}", result.error() == null ? "OK" : result.error());
        return result;
    }
}
