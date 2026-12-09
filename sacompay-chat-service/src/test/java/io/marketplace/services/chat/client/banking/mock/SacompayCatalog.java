package io.marketplace.services.chat.client.banking.mock;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import io.marketplace.services.chat.client.banking.response.Beneficiary;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.model.api.Bank;
import io.marketplace.services.chat.utils.AccountIdentifier;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/** Offline snapshot of the public SacomPay mock, never a live customer directory. */
public final class SacompayCatalog {
    public record Bank(
            String bin,
            String provider,
            String name,
            String description,
            Set<String> aliases,
            boolean supported) {}

    record AccountKey(String bank, String account) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Snapshot<T>(List<T> data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record BankSnapshot(
            String bankCode,
            String bankNapasCode,
            String name,
            String bankLegalName,
            String hintName,
            String hintNameEn,
            boolean isInternalBank,
            List<String> supportedTransferTypes) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record BeneficiarySnapshot(
            String displayName,
            String name,
            String providerCode,
            String identification,
            String creditorDestinationType,
            String destinationOrganization,
            boolean isSaved) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record InquirySnapshot(
            String providerCode, String identification, String displayName, String scenario) {}

    final List<Bank> banks = new ArrayList<>();
    final List<Beneficiary> saved = new ArrayList<>();
    final Map<AccountKey, Recipient> accounts = new HashMap<>();
    final Set<AccountKey> unsafe = new HashSet<>();

    SacompayCatalog() {
        Map<String, String> providers = new HashMap<>();
        for (BankSnapshot item : read("banks", BankSnapshot.class)) {
            String provider = item.bankCode(), bin = item.bankNapasCode();
            if (bin == null || !bin.matches("[0-9]{6}") || provider == null || provider.isBlank()) {
                throw new IllegalStateException("Invalid mock bank mapping");
            }
            Set<String> aliases = new HashSet<>();
            for (String value :
                    Arrays.asList(
                            provider,
                            bin,
                            item.name(),
                            item.bankLegalName(),
                            item.hintName(),
                            item.hintNameEn())) {
                if (value != null && !value.isBlank()) {
                    aliases.add(bankAlias(value));
                }
            }
            if ("MBB".equals(provider)) {
                aliases.addAll(Set.of("mbbank", "mb bank"));
            }
            boolean supported =
                    item.isInternalBank()
                            || item.supportedTransferTypes() != null
                                    && item.supportedTransferTypes().contains("NAPAS");
            banks.add(
                    new Bank(
                            bin,
                            provider,
                            item.name(),
                            item.hintName(),
                            Set.copyOf(aliases),
                            supported));
            if (providers.put(provider, bin) != null) {
                throw new IllegalStateException("Duplicate mock bank provider");
            }
        }
        for (InquirySnapshot item : read("name-inquiry", InquirySnapshot.class)) {
            String bank = providers.get(item.providerCode()), account = item.identification();
            if (bank == null || !AccountIdentifier.valid(account)) {
                throw new IllegalStateException("Invalid mock inquiry account");
            }
            AccountKey key = new AccountKey(bank, account);
            if (accounts.put(key, new Recipient(bank, account, item.displayName())) != null) {
                throw new IllegalStateException("Duplicate mock inquiry account");
            }
            if (Set.of("BLOCKED", "RISK_WARNING").contains(item.scenario())) {
                unsafe.add(key);
            }
        }
        for (BeneficiarySnapshot item : read("beneficiaries", BeneficiarySnapshot.class)) {
            if (!item.isSaved()
                    || !"A".equals(item.creditorDestinationType())
                    || !"D".equals(item.destinationOrganization())) {
                continue;
            }
            String bank = providers.get(item.providerCode()), account = item.identification();
            if (bank == null || !AccountIdentifier.valid(account)) {
                throw new IllegalStateException("Invalid mock saved beneficiary");
            }
            saved.add(
                    new Beneficiary(item.displayName(), new Recipient(bank, account, item.name())));
        }
    }

    public static String bankAlias(String value) {
        return Fixtures.normalize(value).replaceFirst("^ngan hang\\s+", "");
    }

    Bank bank(String value) {
        String alias = bankAlias(value);
        return banks.stream().filter(b -> b.aliases.contains(alias)).findFirst().orElse(null);
    }

    private static <T> List<T> read(String name, Class<T> itemType) {
        try (InputStream stream =
                SacompayCatalog.class.getResourceAsStream("/fixtures/sacompay/" + name + ".json")) {
            if (stream == null) {
                throw new IllegalStateException("Missing mock fixture " + name);
            }
            ObjectMapper mapper = new ObjectMapper();
            JavaType type =
                    mapper.getTypeFactory().constructParametricType(Snapshot.class, itemType);
            Snapshot<T> snapshot = mapper.readValue(stream, type);
            if (snapshot.data() == null || snapshot.data().isEmpty()) {
                throw new IllegalStateException("Invalid mock fixture " + name);
            }
            return List.copyOf(snapshot.data());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read mock fixture " + name, e);
        }
    }
}
