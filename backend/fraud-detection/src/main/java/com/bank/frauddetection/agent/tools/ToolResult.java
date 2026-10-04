package com.bank.frauddetection.agent.tools;

import java.util.HashMap;
import java.util.Map;

/**
 * Structured wrapper for tool output.
 * Unknown fields are represented as the string "UNKNOWN".
 */
public record ToolResult(
        String toolName,
        boolean success,
        Map<String, Object> data
) {

    public static ToolResult success(String toolName, Map<String, Object> data) {
        return new ToolResult(toolName, true, data);
    }

    public static ToolResult failure(String toolName, String reason) {
        Map<String, Object> data = new HashMap<>();
        data.put("error", reason);
        return new ToolResult(toolName, false, data);
    }

    public static ToolResult unknown(String toolName) {
        Map<String, Object> data = new HashMap<>();
        data.put("status", "UNKNOWN");
        return new ToolResult(toolName, false, data);
    }
}
