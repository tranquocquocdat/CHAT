package vn.sacompay.chat.demo;

import vn.sacompay.chat.support.AccountIdentifier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.*;

/** Offline snapshot of the public SacomPay mock, never a live customer directory. */
final class SacompayCatalog {
    record Bank(
            String bin,
            String provider,
            String name,
            String description,
            Set<String> aliases,
            boolean supported) {}

    record Saved(String alias, Fixtures.Recipient recipient) {}

    record AccountKey(String bank, String account) {}

    final List<Bank> banks = new ArrayList<>();
    final List<Saved> saved = new ArrayList<>();
    final Map<AccountKey, Fixtures.Recipient> accounts = new HashMap<>();
    final Set<AccountKey> unsafe = new HashSet<>();

    SacompayCatalog() {
        Map<String, String> providers = new HashMap<>();
        for (JsonNode item : read("banks")) {
            String provider = item.path("bankCode").asText(),
                    bin = item.path("bankNapasCode").asText();
            if (!bin.matches("[0-9]{6}") || provider.isBlank())
                throw new IllegalStateException("Invalid mock bank mapping");
            Set<String> aliases = new HashSet<>();
            for (String field :
                    List.of(
                            "bankCode",
                            "bankNapasCode",
                            "name",
                            "bankLegalName",
                            "hintName",
                            "hintNameEn"))
                if (!item.path(field).asText().isBlank())
                    aliases.add(bankAlias(item.path(field).asText()));
            if ("MBB".equals(provider)) aliases.addAll(Set.of("mbbank", "mb bank"));
            boolean supported = item.path("isInternalBank").asBoolean();
            for (JsonNode type : item.path("supportedTransferTypes"))
                if ("NAPAS".equals(type.asText())) supported = true;
            banks.add(
                    new Bank(
                            bin,
                            provider,
                            item.path("name").asText(),
                            item.path("hintName").asText(),
                            Set.copyOf(aliases),
                            supported));
            if (providers.put(provider, bin) != null)
                throw new IllegalStateException("Duplicate mock bank provider");
        }
        for (JsonNode item : read("name-inquiry")) {
            String bank = providers.get(item.path("providerCode").asText()),
                    account = item.path("identification").asText();
            if (bank == null || !AccountIdentifier.valid(account))
                throw new IllegalStateException("Invalid mock inquiry account");
            AccountKey key = new AccountKey(bank, account);
            if (accounts.put(
                            key,
                            new Fixtures.Recipient(
                                    bank, account, item.path("displayName").asText()))
                    != null) throw new IllegalStateException("Duplicate mock inquiry account");
            if (Set.of("BLOCKED", "RISK_WARNING").contains(item.path("scenario").asText()))
                unsafe.add(key);
        }
        for (JsonNode item : read("beneficiaries")) {
            if (!item.path("isSaved").asBoolean()
                    || !"A".equals(item.path("creditorDestinationType").asText())
                    || !"D".equals(item.path("destinationOrganization").asText())) continue;
            String bank = providers.get(item.path("providerCode").asText()),
                    account = item.path("identification").asText();
            if (bank == null || !AccountIdentifier.valid(account))
                throw new IllegalStateException("Invalid mock saved beneficiary");
            saved.add(
                    new Saved(
                            item.path("displayName").asText(),
                            new Fixtures.Recipient(bank, account, item.path("name").asText())));
        }
    }

    static String bankAlias(String value) {
        return Fixtures.normalize(value).replaceFirst("^ngan hang\\s+", "");
    }

    Bank bank(String value) {
        String alias = bankAlias(value);
        return banks.stream().filter(b -> b.aliases.contains(alias)).findFirst().orElse(null);
    }

    static JsonNode read(String name) {
        try (var stream =
                SacompayCatalog.class.getResourceAsStream("/fixtures/sacompay/" + name + ".json")) {
            if (stream == null) throw new IllegalStateException("Missing mock fixture " + name);
            JsonNode data = new ObjectMapper().readTree(stream).path("data");
            if (!data.isArray() || data.isEmpty())
                throw new IllegalStateException("Invalid mock fixture " + name);
            return data;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read mock fixture " + name, e);
        }
    }
}
