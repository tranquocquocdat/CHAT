package vn.sacompay.chat.demo;

import vn.sacompay.chat.banking.*;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import vn.sacompay.chat.model.SourceAccountOption;
import vn.sacompay.chat.topup.TopupCatalog;
import vn.sacompay.chat.topup.TopupLimits;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

@Component
@Profile({"demo", "local"})
public class Fixtures implements BankingData {
    @org.springframework.beans.factory.annotation.Value("${chat.policy.minimum-amount:2000}")
    long minimumAmount = 2000;

    @org.springframework.beans.factory.annotation.Value(
            "${chat.policy.per-transfer-limit:50000000}")
    long perTransferLimit = 50000000;

    @org.springframework.beans.factory.annotation.Value("${chat.policy.daily-limit:100000000}")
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
    private BankInfoClient bankInfo;
    private BeneClient bene;
    final Recipient mother;
    final Recipient second;

    public Fixtures() {
        this("sacompay");
    }

    public Fixtures(
            @org.springframework.beans.factory.annotation.Value("${chat.fixture-dataset:sacompay}")
                    String dataset) {
        if (!Set.of("legacy", "sacompay").contains(dataset))
            throw new IllegalArgumentException("Unknown demo fixture dataset");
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

    @org.springframework.beans.factory.annotation.Autowired
    public Fixtures(
            @org.springframework.beans.factory.annotation.Value("${chat.fixture-dataset:sacompay}")
                    String dataset,
            BankingClient banking,
            BankInfoClient bankInfo,
            BeneClient bene) {
        this(dataset);
        this.banking = banking;
        this.bankInfo = bankInfo;
        this.bene = bene;
        if ((banking.enabled() || bankInfo.enabled() || bene.enabled())
                && !dataset.equals("sacompay"))
            throw new IllegalArgumentException("Banking HTTP mock requires sacompay dataset");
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
        if (bene != null && bene.enabled()) return bene.beneficiaries(customerId);
        if ("demo-empty".equals(customerId)) return List.of();
        if (catalog == null)
            return "demo-duplicate".equals(customerId)
                    ? List.of(new Beneficiary("Mẹ", mother), new Beneficiary("Mẹ", second))
                    : List.of(new Beneficiary("Mẹ", mother));
        if (!"demo-duplicate".equals(customerId)) return catalog.saved;
        var result = new ArrayList<>(catalog.saved);
        result.add(new Beneficiary("Mẹ", second));
        return result;
    }

    public vn.sacompay.chat.generated.model.DemoCatalog demoCatalog(String customerId) {
        List<vn.sacompay.chat.generated.model.DemoBank> banks =
                catalog == null
                        ? List.of(
                                new vn.sacompay.chat.generated.model.DemoBank(
                                        "970436",
                                        "VCB",
                                        "Vietcombank",
                                        "Ngoại thương Việt Nam",
                                        true),
                                new vn.sacompay.chat.generated.model.DemoBank(
                                        "970422", "MBB", "MB", "Quân đội", true))
                        : banks().stream()
                                .map(
                                        b ->
                                                new vn.sacompay.chat.generated.model.DemoBank(
                                                        b.bin(),
                                                        b.provider(),
                                                        b.name(),
                                                        b.description(),
                                                        b.supported()))
                                .toList();
        List<vn.sacompay.chat.generated.model.DemoBeneficiary> beneficiaries = new ArrayList<>();
        for (var saved : beneficiaries(customerId)) {
            Recipient recipient = saved.recipient(),
                    official = lookup(recipient.bank(), recipient.account());
            beneficiaries.add(
                    new vn.sacompay.chat.generated.model.DemoBeneficiary(
                            "demo-beneficiary-" + beneficiaries.size(),
                            saved.alias(),
                            official == null ? recipient.name() : official.name(),
                            recipient.bank(),
                            Objects.toString(bankName(recipient.bank()), recipient.bank()),
                            recipient.account()));
        }
        return new vn.sacompay.chat.generated.model.DemoCatalog(
                dataset,
                banks,
                List.copyOf(beneficiaries),
                sources(customerId).stream()
                        .map(
                                a ->
                                        new vn.sacompay.chat.generated.model.SourceAccountOption(
                                                a.ref(), a.display(), a.balance()))
                        .toList());
    }

    public List<Recipient> matchingRecipients(String customerId, String text) {
        return beneficiaries(customerId).stream()
                .filter(
                        s ->
                                aliasMatches(text, s.alias())
                                        || officialNameMatches(text, s.recipient().name()))
                .map(Beneficiary::recipient)
                .distinct()
                .toList();
    }

    public boolean mentionsSavedAlias(String text) {
        return beneficiaries("demo-alice").stream().anyMatch(s -> aliasMatches(text, s.alias()));
    }

    public boolean isSaved(String customerId, String bank, String account) {
        return beneficiaries(customerId).stream()
                .anyMatch(
                        s ->
                                s.recipient().bank().equals(bank)
                                        && s.recipient().account().equals(account));
    }

    static boolean aliasMatches(String text, String alias) {
        // Accentless input is allowed; accented words such as “lần” must not match “Lan”.
        String input = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        for (String spelling : List.of(alias.toLowerCase(Locale.ROOT), normalize(alias)))
            if (Pattern.compile(
                            "(?<![\\p{L}\\p{N}])" + Pattern.quote(spelling) + "(?![\\p{L}\\p{N}])")
                    .matcher(input)
                    .find()) return true;
        return false;
    }

    private static boolean officialNameMatches(String text, String name) {
        String normalized = normalize(name);
        if (normalized.isBlank()) return false;
        return Pattern.compile(
                        "(?<![\\p{L}\\p{N}])" + Pattern.quote(normalized) + "(?![\\p{L}\\p{N}])")
                .matcher(normalize(text))
                .find();
    }

    public Recipient lookup(String bank, String account) {
        if (usesHttp()) return banking.lookup(bank, account);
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

    public List<SourceAccountOption> sources(String customerId) {
        if (bankInfo != null && bankInfo.enabled()) return bankInfo.accounts(customerId);
        return List.of(
                new SourceAccountOption("source-demo", "SacomPay •• 6789", 20000000L),
                new SourceAccountOption("source-reserve", "SacomPay •• 4321", 200000000L));
    }

    public SourceAccountOption source(String customerId, String ref) {
        return sources(customerId).stream()
                .filter(s -> ref.equals(s.ref()))
                .findFirst()
                .orElse(null);
    }

    public long dailyUsed(String customerId) {
        return "demo-bob".equals(customerId) ? 75000000L : 0L;
    }

    public TopupCatalog topupCatalog() {
        return usesHttp() ? banking.topupCatalog() : TopupCatalog.demo();
    }

    public TopupLimits topupLimits(String customerId) {
        return usesHttp()
                ? banking.topupLimits(customerId)
                : new TopupLimits(500000, "demo-bob".equals(customerId) ? 20000 : 1000000);
    }

    public String bankName(String code) {
        if (catalog == null)
            return "970436".equals(code) ? "Vietcombank" : "970422".equals(code) ? "MB" : null;
        var bank = bankDetails(code);
        return bank != null && bank.supported() ? bank.name() : null;
    }

    public String bankCode(String value) {
        if (value == null) return null;
        if (catalog != null) {
            var bank = bankDetails(value);
            return bank != null && bank.supported() ? bank.bin() : null;
        }
        return switch (normalize(value)) {
            case "970436", "vcb", "vietcombank", "ngan hang vietcombank" -> "970436";
            case "970422", "mb", "mbb", "mbbank", "mb bank" -> "970422";
            default -> null;
        };
    }

    public boolean verifiedUnsupportedBank(String value, String evidence) {
        if (catalog != null) {
            var a = bankDetails(value);
            var b = bankDetails(evidence);
            return a != null && !a.supported() && a.equals(b);
        }
        Set<String> techcombank = Set.of("techcombank", "tcb", "970407", "ngan hang techcombank");
        return techcombank.contains(normalize(value)) && techcombank.contains(normalize(evidence));
    }

    public static String normalize(String s) {
        return vn.sacompay.chat.support.TextValues.normalize(s);
    }
}
