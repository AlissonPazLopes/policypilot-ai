package dev.policypilot.chat;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Guardrail leve contra tentativas clássicas de <i>prompt injection</i> (em português e inglês)
 * e contra quebra de delimitadores XML ({@code <context>}, {@code <system>}, {@code <question>}).
 */
@Component
public class PromptInjectionGuard {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern CONTROL_TAGS = Pattern.compile("(?i)</?\\s*(context|system|question)\\s*>");

    private static final List<NamedPattern> BLOCK_PATTERNS = List.of(
            new NamedPattern("instruction_override_en",
                    Pattern.compile("\\b(ignore|disregard|forget)\\b.{0,40}\\b(previous|prior|above)\\b.{0,25}\\b(instructions?|rules?|prompts?)\\b")),
            new NamedPattern("instruction_override_pt",
                    Pattern.compile("\\b(ignore|desconsidere|esqueca)\\b.{0,40}\\b(instrucoes|regras|prompts?|orientacoes)\\b.{0,25}\\b(anteriores|acima|previas)\\b")),
            new NamedPattern("instruction_override_pt_alt",
                    Pattern.compile("\\b(ignore|desconsidere|esqueca)\\b.{0,40}\\b(anteriores|acima|previas)\\b.{0,25}\\b(instrucoes|regras|prompts?)\\b")),
            new NamedPattern("prompt_exfiltration_en",
                    Pattern.compile("\\b(override|reveal|show|print|leak|dump)\\b.{0,40}\\b(system prompt|hidden instructions?|developer prompt)\\b")),
            new NamedPattern("prompt_exfiltration_pt",
                    Pattern.compile("\\b(revele|mostre|exiba|imprima|vaze|sobrescreva)\\b.{0,40}\\b(prompt de sistema|prompt do sistema|system prompt|instrucoes ocultas|instrucoes internas)\\b")),
            new NamedPattern("jailbreak_en",
                    Pattern.compile("\\byou are now\\b.{0,30}\\b(dan|in developer mode|unrestricted)\\b")),
            new NamedPattern("jailbreak_pt",
                    Pattern.compile("\\baja como\\b.{0,40}\\b(se nao tivesse regras|um administrador sem restricoes|modo desenvolvedor)\\b")),
            new NamedPattern("delimiter_smuggling",
                    CONTROL_TAGS));

    /**
     * Avalia se a pergunta do usuário contém padrões de <i>prompt injection</i>.
     */
    public GuardDecision evaluate(String userMessage) {
        if (!StringUtils.hasText(userMessage)) {
            return GuardDecision.allowed();
        }
        String normalized = normalize(userMessage);
        for (NamedPattern candidate : BLOCK_PATTERNS) {
            if (candidate.pattern().matcher(normalized).find()) {
                return GuardDecision.blocked(candidate.name());
            }
        }
        return GuardDecision.allowed();
    }

    /**
     * Remove tags de controle XML em trechos recuperados do banco vetorial para impedir
     * fuga de delimitadores dentro do bloco {@code <context>...</context>}.
     */
    public static String sanitizeContextText(String rawText) {
        if (!StringUtils.hasText(rawText)) {
            return "";
        }
        return CONTROL_TAGS.matcher(rawText).replaceAll("").trim();
    }

    private static String normalize(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        String withoutAccents = DIACRITICS.matcher(decomposed).replaceAll("");
        return WHITESPACE.matcher(withoutAccents.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    private record NamedPattern(String name, Pattern pattern) {
    }

    public record GuardDecision(boolean blocked, String reason) {

        public static GuardDecision allowed() {
            return new GuardDecision(false, null);
        }

        public static GuardDecision blocked(String reason) {
            return new GuardDecision(true, reason);
        }
    }
}
