package com.keevo.shared.infrastructure.export;

import com.keevo.shared.event.catalog.campaign.WhatsAppCampaignChangedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P07 (AUD-4..AUD-6) — every action, object type and before / after / metadata key written to the audit log has a
 * French label in {@link AuditLabels} (or is hidden), so neither the export nor the app ever humanizes an English key.
 * The writers are read as source: {@code AuditEventListener} (every {@code write}/{@code writeRaw} call and every
 * {@code map(…)} key), {@code ModuleLifecycleService}, {@code FinalizeStep} (with its flattened import counters), the
 * custom role services, and the services that build the before / after maps carried by events.
 */
class AuditLabelsCompletenessTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "keevo");
    private static final Path LISTENER = SRC.resolve("shared/infrastructure/web/AuditEventListener.java");
    private static final Path MODULES = SRC.resolve("shared/module/application/ModuleLifecycleService.java");
    private static final Path FINALIZE = SRC.resolve("migration/application/step/FinalizeStep.java");
    private static final List<Path> ROLE_WRITERS = List.of(
            SRC.resolve("identity/role/application/service/CustomRoleService.java"),
            SRC.resolve("identity/role/application/service/CustomRoleAssignmentService.java"));
    /** Services building the before / after maps that events carry to the listener. */
    private static final List<Path> MAP_BUILDERS = List.of(
            SRC.resolve("crm/contact/application/usecase/UpdateSupplierUseCase.java"),
            SRC.resolve("crm/contact/application/usecase/UpdateClientUseCase.java"),
            SRC.resolve("identity/company/application/service/CompanyProfileService.java"),
            SRC.resolve("identity/onboarding/application/service/UpdateReportPreferencesService.java"),
            SRC.resolve("catalog/product/application/usecase/UpdateProductUseCase.java"));

    private static final Pattern UPPER_LITERAL = Pattern.compile("\"([A-Z][A-Z0-9]*(?:_[A-Z0-9]*)+|[A-Z]{3,})\"");
    private static final Pattern STRING_LITERAL = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern PUT_KEY =
            Pattern.compile("\\b(?:after|before|metadata|values|m|map|was|now)\\.put\\(\\s*\"([A-Za-z]+)\"");
    private static final Pattern DIFF_KEY = Pattern.compile("\\bdiff\\(\\s*\"([A-Za-z]+)\"");
    private static final Pattern CONSTANT = Pattern.compile("static final String (\\w+) = \"([^\"]*)\";");
    private static final Pattern FLAT_COUNT = Pattern.compile("Map\\.entry\\([^,]+,\\s*\"([A-Za-z]+)\"\\)");

    @Test
    @DisplayName("every action written by AuditEventListener and the other writers has a French title")
    void actions() throws IOException {
        Set<String> missing = new TreeSet<>();
        String listener = read(LISTENER);
        Matcher m = UPPER_LITERAL.matcher(listener);
        while (m.find()) {
            String code = m.group(1);
            if (code.endsWith("_")) {
                continue; // a prefix: checked with its suffixes below
            }
            if (!AuditLabels.ACTIONS.containsKey(code) && !AuditLabels.VALUES.containsKey(code)) missing.add(code);
        }
        for (WhatsAppCampaignChangedEvent.Change change : WhatsAppCampaignChangedEvent.Change.values()) {
            String code = "WHATSAPP_CAMPAIGN_" + change.name();
            if (!AuditLabels.ACTIONS.containsKey(code)) missing.add(code);
        }
        for (Path writer : List.of(MODULES, FINALIZE)) {
            Matcher c = CONSTANT.matcher(read(writer));
            while (c.find()) {
                if (c.group(1).startsWith("ACTION") && !AuditLabels.ACTIONS.containsKey(c.group(2))) {
                    missing.add(c.group(2));
                }
                if (c.group(1).startsWith("KIND_") && !AuditLabels.VALUES.containsKey(c.group(2))) {
                    missing.add(c.group(2));
                }
            }
        }
        for (Path writer : ROLE_WRITERS) {
            Matcher r = Pattern.compile("\"(ROLE_[A-Z_]+)\"").matcher(read(writer));
            while (r.find()) {
                if (!AuditLabels.ACTIONS.containsKey(r.group(1))) missing.add(r.group(1));
            }
        }
        assertThat(missing).as("actions / codes without a French label").isEmpty();
    }

    @Test
    @DisplayName("every object type written to the audit log has a French noun")
    void entityTypes() throws IOException {
        Set<String> types = new TreeSet<>();
        String listener = read(LISTENER);
        for (List<String> args : calls(listener, "write(", "writeRaw(")) {
            if (args.size() < 4) continue;
            literals(args.get(3), types);
        }
        for (Path writer : List.of(MODULES, FINALIZE)) {
            Matcher c = CONSTANT.matcher(read(writer));
            while (c.find()) {
                if (c.group(1).equals("ENTITY_TYPE")) types.add(c.group(2));
            }
        }
        for (Path writer : ROLE_WRITERS) {
            for (List<String> args : calls(read(writer), "AuditPort.AuditEntry(")) {
                if (args.size() > 3) literals(args.get(3), types);
            }
        }
        assertThat(types).as("object types found").contains("Product", "Sale", "Module", "Tenant", "Role");
        assertThat(types.stream().filter(t -> !AuditLabels.ENTITY_TYPES.containsKey(t)).toList())
                .as("object types without a French noun").isEmpty();
    }

    @Test
    @DisplayName("every before / after / metadata key is labelled (FIELDS, CONTEXT, VALUES) or hidden")
    void keys() throws IOException {
        Set<String> keys = new TreeSet<>();
        String listener = read(LISTENER);
        for (List<String> args : calls(listener, "map(", "Map.of(")) {
            for (int i = 0; i < args.size(); i += 2) {
                String arg = args.get(i).replaceAll("//[^\n]*", "").strip();
                Matcher lit = Pattern.compile("^\"([A-Za-z]+)\"$").matcher(arg);
                if (lit.matches()) keys.add(lit.group(1));
            }
        }
        collect(PUT_KEY, listener, keys);
        for (Path writer : List.of(MODULES, FINALIZE)) {
            collect(PUT_KEY, read(writer), keys);
        }
        for (Path writer : ROLE_WRITERS) {
            collect(PUT_KEY, read(writer), keys);
        }
        for (Path builder : MAP_BUILDERS) {
            String text = read(builder);
            collect(PUT_KEY, text, keys);
            collect(DIFF_KEY, text, keys);
            for (List<String> args : calls(text, " map(", "(map(")) {
                if (!args.isEmpty()) literals(args.get(0), keys);
            }
        }
        Set<String> flat = new TreeSet<>();
        collect(FLAT_COUNT, read(FINALIZE), flat);
        assertThat(flat).as("flattened import counters").contains("clientsImportes", "produitsImportes");
        keys.addAll(flat);
        assertThat(keys).as("keys found").contains("paymentMethod", "dueDate", "pack", "modulesActives", "kind",
                "forcedProductNames", "counts");

        List<String> missing = keys.stream().filter(k -> !labelled(k)).toList();
        assertThat(missing).as("keys without a French label (humanized in English otherwise)").isEmpty();

        // P07 review — a label that is just the humanized key reads as English on screen (« Active »): only the
        // words that are the same in French may stay so, each one checked by hand
        java.util.Set<String> sameInFrench = java.util.Set.of("type", "description", "format", "mode", "module",
                "logo", "photo", "active", "source", "justification", "motif", "pack", "statut"); // French keys
        List<String> englishLooking = keys.stream()
                .filter(k -> !AuditChangesFormatter.isHiddenKey(k) && !sameInFrench.contains(k))
                .filter(k -> {
                    String label = AuditLabels.FIELDS.getOrDefault(k, AuditLabels.CONTEXT.get(k));
                    return label != null && label.equals(ExportValues.humanize(k));
                }).toList();
        assertThat(englishLooking).as("labels identical to the humanized key").isEmpty();
        assertThat(keys).contains("accountActive");
    }

    @Test
    @DisplayName("payment method codes are written in French; a French or free text stays as it is")
    void paymentMethods() {
        assertThat(AuditLabels.paymentMethodLabel("cash")).isEqualTo("Espèces");
        assertThat(AuditLabels.paymentMethodLabel("mobile_money")).isEqualTo("Mobile Money");
        assertThat(AuditLabels.paymentMethodLabel("MOBILE_MONEY")).isEqualTo("Mobile Money");
        assertThat(AuditLabels.paymentMethodLabel("bank_transfer")).isEqualTo("Virement bancaire");
        assertThat(AuditLabels.paymentMethodLabel("Espèces")).isEqualTo("Espèces");
        assertThat(AuditLabels.paymentMethodLabel(null)).isNull();
        assertThat(AuditChangesFormatter.formatValue("paymentMethod", "cash")).isEqualTo("Espèces");
        assertThat(AuditChangesFormatter.formatValue("method", "cash")).isEqualTo("Espèces");
        assertThat(AuditChangesFormatter.formatValue("method", "mobile_money")).isEqualTo("Mobile Money");
        assertThat(AuditLabels.VALUES.get("BUNDLE")).isEqualTo("Pack appliqué");
        assertThat(AuditLabels.VALUES.get("FORCED")).isEqualTo("Désactivation forcée");
    }

    private static boolean labelled(String key) {
        return AuditLabels.FIELDS.containsKey(key) || AuditLabels.CONTEXT.containsKey(key)
                || AuditLabels.VALUES.containsKey(key) || AuditChangesFormatter.isHiddenKey(key);
    }

    private static void collect(Pattern pattern, String text, Set<String> into) {
        Matcher m = pattern.matcher(text);
        while (m.find()) into.add(m.group(1));
    }

    private static void literals(String arg, Set<String> into) {
        Matcher m = STRING_LITERAL.matcher(arg);
        while (m.find()) into.add(m.group(1));
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    /** Top-level arguments of every call whose text starts with one of {@code openers} (each ending with '('). */
    static List<List<String>> calls(String source, String... openers) {
        List<List<String>> result = new ArrayList<>();
        for (String opener : openers) {
            int from = 0;
            while ((from = source.indexOf(opener, from)) >= 0) {
                int start = from + opener.length();
                // skip declarations such as "private static Map<String, Object> map(Object... keyValues)"
                List<String> args = arguments(source, start);
                if (args != null) result.add(args);
                from = start;
            }
        }
        return result;
    }

    /** Splits the arguments of the call whose '(' is just before {@code start}; null when unbalanced. */
    private static List<String> arguments(String s, int start) {
        List<String> args = new ArrayList<>();
        int depth = 0;
        StringBuilder current = new StringBuilder();
        boolean inString = false;
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inString) {
                current.append(c);
                if (c == '\\' && i + 1 < s.length()) {
                    current.append(s.charAt(++i));
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '/' && i + 1 < s.length() && s.charAt(i + 1) == '/') {
                int eol = s.indexOf('\n', i);
                i = eol < 0 ? s.length() : eol; // a line comment: neither commas nor parentheses count
                continue;
            }
            switch (c) {
                case '"' -> {
                    inString = true;
                    current.append(c);
                }
                case '(', '{', '[' -> {
                    depth++;
                    current.append(c);
                }
                case ')', '}', ']' -> {
                    if (depth == 0) {
                        if (!current.toString().isBlank()) args.add(current.toString());
                        return args;
                    }
                    depth--;
                    current.append(c);
                }
                case ',' -> {
                    if (depth == 0) {
                        args.add(current.toString());
                        current.setLength(0);
                    } else {
                        current.append(c);
                    }
                }
                default -> current.append(c);
            }
        }
        return null;
    }
}
