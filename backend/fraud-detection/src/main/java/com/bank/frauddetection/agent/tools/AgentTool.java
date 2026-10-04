package com.bank.frauddetection.agent.tools;

/**
 * Contract for all agent tools. Each tool must validate its input,
 * enforce bankId isolation, and handle missing data gracefully.
 */
public interface AgentTool {

    ToolResult execute(ToolContext ctx);
}
