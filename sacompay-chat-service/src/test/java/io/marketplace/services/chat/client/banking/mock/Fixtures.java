package io.marketplace.services.chat.client.banking.mock;

import io.marketplace.services.chat.client.banking.BankInfoClient;
import io.marketplace.services.chat.client.banking.BankingClient;
import io.marketplace.services.chat.client.banking.BankingData;
import io.marketplace.services.chat.client.banking.BeneClient;
import io.marketplace.services.chat.client.banking.FixtureBankInfoClient;
import io.marketplace.services.chat.client.banking.FixtureBeneClient;
import io.marketplace.services.chat.client.banking.TopupData;
import io.marketplace.services.chat.client.banking.mock.SacompayCatalog.Bank;
import io.marketplace.services.chat.client.banking.response.Beneficiary;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.client.banking.response.TopupLimits;
import io.marketplace.services.chat.feature.transfer.support.BeneficiaryOptions;
import io.marketplace.services.chat.model.api.DemoBank;
import io.marketplace.services.chat.model.api.DemoBeneficiary;
import io.marketplace.services.chat.model.api.DemoCatalog;
import io.marketplace.services.chat.model.api.SourceAccountOption;
import io.marketplace.services.chat.utils.TextValues;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.ArrayList;

@Component
@Profile({"demo", "local", "debug"})
public class Fixtures implements BankingData, BankInfoClient, BeneClient {
    @Override
    public io.marketplace.services.chat.client.banking.response.MobileProvider mobileProvider(
            String phone) {
        return TopupData.provider(phone);
    }

    @Value("${chat.policy.minimum-amount:2000}")
    long minimumAmount = 2000;

    @Value("${chat.policy.per-transfer-limit:50000000}")
    long perTransferLimit = 50000000;

    @Value("${chat.policy.daily-limit:100000000}")
    long dailyLimit = 100000000;

    public long minimumAmount() {
        return minimumAmount;
    }

    public long perTransferLimit() {
        return perTransferLimit;
    }

    public long dailyLimit() {
        return dailyLimit;
    }

    private final SacompayCatalog catalog;
    private final String dataset;
    private BankingClient banking;
    private FixtureBankInfoClient bankInfo;
    private FixtureBeneClient bene;
    final Recipient mother;
    final Recipient second;

    public Fixtures() {
        this("sacompay");
    }

    public Fixtures(@Value("${chat.fixture-dataset:sacompay}") String dataset) {
        if (!Set.of("legacy", "sacompay").contains(dataset)) {
            throw new IllegalArgumentException("Unknown demo fixture dataset");
        }
        this.dataset = dataset;
        catalog = dataset.equals("sacompay") ? new SacompayCatalog() : null;
        mother =
                catalog == null
                        ? new Recipient("970436", "0123456789", "NGUYEN THI LAN")
                        : catalog.saved.stream()
                                .filter(s -> normalize(s.alias()).equals("me"))
                                .findFirst()
                                .orElseThrow()
                                .recipient();
        second =
                catalog == null
                        ? new Recipient("970422", "0000123456", "TRAN THI MAI")
                        : catalog.saved.getFirst().recipient();
    }

    @Autowired
    public Fixtures(
            @Value("${chat.fixture-dataset:sacompay}") String dataset,
            BankingClient banking,
            FixtureBankInfoClient bankInfo,
            FixtureBeneClient bene) {
        this(dataset);
        this.banking = banking;
        this.bankInfo = bankInfo;
        this.bene = bene;
        if ((banking.enabled() || bankInfo.enabled() || bene.enabled())
                && !dataset.equals("sacompay")) {
            throw new IllegalArgumentException("Banking HTTP mock requires sacompay dataset");
        }
    }

    private boolean usesHttp() {
        return banking != null && banking.enabled();
    }

    private List<SacompayCatalog.Bank> banks() {
        return usesHttp() ? banking.banks() : catalog.banks;
    }

    private SacompayCatalog.Bank bankDetails(String value) {
        return usesHttp() ? banking.bank(value) : catalog.bank(value);
    }

    @Override
    public List<Beneficiary> beneficiaries(String customerId) {
        if (bene != null && bene.enabled()) {
            return bene.beneficiaries(customerId);
        }
        if ("demo-empty".equals(customerId)) {
            return List.of();
        }
        if (catalog == null) {
            return "demo-duplicate".equals(customerId)
                    ? List.of(new Beneficiary("Mẹ", mother), new Beneficiary("Mẹ", second))
                    : List.of(new Beneficiary("Mẹ", mother));
        }
        if (!"demo-duplicate".equals(customerId)) {
            return catalog.saved;
        }
        ArrayList<Beneficiary> result = new ArrayList<>(catalog.saved);
        result.add(new Beneficiary("Mẹ", second));
        return result;
    }

    public DemoCatalog demoCatalog(String customerId) {
        List<DemoBank> banks =
                catalog == null
                        ? List.of(
                                new DemoBank(
                                        "970436",
                                        "VCB",
                                        "Vietcombank",
                                        "Ngoại thương Việt Nam",
                                        true),
                                new DemoBank("970422", "MBB", "MB", "Quân đội", true))
                        : banks().stream()
                                .map(
                                        b ->
                                                new DemoBank(
                                                        b.bin(),
                                                        b.provider(),
                                                        b.name(),
                                                        b.description(),
                                                        b.supported()))
                                .toList();
        List<DemoBeneficiary> beneficiaries = new ArrayList<>();
        for (Beneficiary saved : beneficiaries(customerId)) {
            Recipient recipient = saved.recipient(),
                    official = lookup(recipient.bank(), recipient.account());
            beneficiaries.add(
                    new DemoBeneficiary(
                            "demo-beneficiary-" + beneficiaries.size(),
                            saved.alias(),
                            official == null ? recipient.name() : official.name(),
                            recipient.bank(),
                            Objects.toString(bankName(recipient.bank()), recipient.bank()),
                            recipient.account()));
        }
        return new DemoCatalog(
                dataset,
                banks,
                List.copyOf(beneficiaries),
                accounts(customerId).stream()
                        .map(a -> new SourceAccountOption(a.ref(), a.display(), a.balance()))
                        .toList());
    }

    public List<Recipient> matchingRecipients(String customerId, String text) {
        return BeneficiaryOptions.matchingRecipients(beneficiaries(customerId), text);
    }

    public boolean mentionsSavedAlias(String text) {
        return beneficiaries("demo-alice").stream()
                .anyMatch(s -> BeneficiaryOptions.aliasMatches(text, s.alias()));
    }

    public boolean isSaved(String customerId, String bank, String account) {
        return beneficiaries(customerId).stream()
                .anyMatch(
                        s ->
                                s.recipient().bank().equals(bank)
                                        && s.recipient().account().equals(account));
    }

    public Recipient lookup(String bank, String account) {
        if (usesHttp()) {
            return banking.lookup(bank, account);
        }
        return catalog == null
                ? List.of(
                                mother,
                                second,
                                new Recipient("970436", "0999999998", "DEMO RISK ACCOUNT"))
                        .stream()
                        .filter(r -> r.bank().equals(bank) && r.account().equals(account))
                        .findFirst()
                        .orElse(null)
                : bankName(bank) == null
                        ? null
                        : catalog.accounts.get(new SacompayCatalog.AccountKey(bank, account));
    }

    public boolean risky(String bank, String account) {
        return catalog == null
                ? "970436".equals(bank) && "0999999998".equals(account)
                : catalog.unsafe.contains(new SacompayCatalog.AccountKey(bank, account));
    }

    public List<FundingAccountOption> accounts(String customerId) {
        if (bankInfo != null && bankInfo.enabled()) {
            return bankInfo.accounts(customerId);
        }
        return List.of(
                new FundingAccountOption("source-demo", "SacomPay •• 6789", 20000000L),
                new FundingAccountOption("source-reserve", "SacomPay •• 4321", 200000000L));
    }

    public FundingAccountOption source(String customerId, String ref) {
        return accounts(customerId).stream()
                .filter(s -> ref.equals(s.ref()))
                .findFirst()
                .orElse(null);
    }

    public long dailyUsed(String customerId) {
        return "demo-bob".equals(customerId) ? 75000000L : 0L;
    }

    public TopupCatalog topupCatalog() {
        return usesHttp() ? banking.topupCatalog() : TopupData.catalog();
    }

    public TopupLimits topupLimits(String customerId) {
        return usesHttp()
                ? banking.topupLimits(customerId)
                : new TopupLimits(500000, "demo-bob".equals(customerId) ? 20000 : 1000000);
    }

    public String bankName(String code) {
        if (catalog == null) {
            return "970436".equals(code) ? "Vietcombank" : "970422".equals(code) ? "MB" : null;
        }
        Bank bank = bankDetails(code);
        return bank != null && bank.supported() ? bank.name() : null;
    }

    public String bankCode(String value) {
        if (value == null) {
            return null;
        }
        if (catalog != null) {
            Bank bank = bankDetails(value);
            return bank != null && bank.supported() ? bank.bin() : null;
        }
        return switch (normalize(value)) {
            case "970436", "vcb", "vietcombank", "ngan hang vietcombank" -> "970436";
            case "970422", "mb", "mbb", "mbbank", "mb bank" -> "970422";
            default -> null;
        };
    }

    @Override
    public io.marketplace.services.chat.client.banking.response.BankInfo bankByNapasCode(
            String napasCode) {
        if (catalog != null) {
            // This historical test banking adapter uses NAPAS codes as its provider codes.
            return banks().stream()
                    .filter(b -> b.supported() && b.bin().equals(napasCode))
                    .map(
                            b ->
                                    new io.marketplace.services.chat.client.banking.response
                                            .BankInfo(b.bin(), b.name()))
                    .findFirst()
                    .orElse(null);
        }
        return switch (Objects.toString(napasCode, "")) {
            case "970436" ->
                    new io.marketplace.services.chat.client.banking.response.BankInfo(
                            "970436", "Vietcombank");
            case "970422" ->
                    new io.marketplace.services.chat.client.banking.response.BankInfo(
                            "970422", "MB");
            default -> null;
        };
    }

    public boolean verifiedUnsupportedBank(String value, String evidence) {
        if (catalog != null) {
            Bank a = bankDetails(value);
            Bank b = bankDetails(evidence);
            return a != null && !a.supported() && a.equals(b);
        }
        Set<String> techcombank = Set.of("techcombank", "tcb", "970407", "ngan hang techcombank");
        return techcombank.contains(normalize(value)) && techcombank.contains(normalize(evidence));
    }

    public static String normalize(String s) {
        return TextValues.normalize(s);
    }
}
