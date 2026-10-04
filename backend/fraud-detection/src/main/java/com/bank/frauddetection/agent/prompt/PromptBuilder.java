package com.bank.frauddetection.agent.prompt;

import com.bank.frauddetection.agent.tools.ToolResult;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class PromptBuilder {

    private static final Logger log = LoggerFactory.getLogger(PromptBuilder.class);

    private static final Pattern INJECTION_PATTERN = Pattern.compile(
            "(?i)(ignore\\s+previous\\s+instructions|system\\s*:|you\\s+are\\s+now\\s+|\\[\\s*inst\\s*\\]|<\\s*system\\s*>|forget\\s+everything)",
            Pattern.CASE_INSENSITIVE
    );

    private static final String REDACTED = "[REDACTED_INJECTION_ATTEMPT]";

    /**
     * Builds the user prompt from a list of ToolResults, wrapping each in XML tool tags.
     * Detects and redacts prompt injection patterns in data values.
     */
    public String build(List<ToolResult> toolResults) {
        StringBuilder sb = new StringBuilder();
        sb.append("<evidence>\n");
        for (ToolResult result : toolResults) {
            sb.append("  <tool name=\"").append(sanitize(result.toolName())).append("\"");
            sb.append(" success=\"").append(result.success()).append("\">\n");
            for (Map.Entry<String, Object> entry : result.data().entrySet()) {
                String key = sanitize(entry.getKey());
                String value = sanitizeValue(entry.getValue());
                sb.append("    <field key=\"").append(key).append("\">").append(value).append("</field>\n");
            }
            sb.append("  </tool>\n");
        }
        sb.append("</evidence>\n");
        sb.append("\nAnalyze the evidence above and return the JSON response as instructed.");
        return sb.toString();
    }

    private String sanitize(String input) {
        if (input == null) return "unknown";
        return detectAndRedactInjection(input);
    }

    private String sanitizeValue(Object value) {
        if (value == null) return "UNKNOWN";
        String str = String.valueOf(value);
        return detectAndRedactInjection(str);
    }

    private String detectAndRedactInjection(String input) {
        if (INJECTION_PATTERN.matcher(input).find()) {
            log.warn("PROMPT_INJECTION_DETECTED pattern found in input data, redacting. Snippet={}",
                    input.length() > 60 ? input.substring(0, 60) + "..." : input);
            return REDACTED;
        }
        return input;
    }
}
