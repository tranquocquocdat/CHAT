package vn.sacompay.chat.banking;

import java.util.List;
import vn.sacompay.chat.model.SourceAccountOption;
import vn.sacompay.chat.topup.TopupCatalog;
import vn.sacompay.chat.topup.TopupLimits;

/** Business data required by Chat, independent of demo fixtures and upstream JSON. */
public interface BankingData {
    List<SourceAccountOption> sources(String customerId);

    default SourceAccountOption source(String customerId, String ref) {
        return sources(customerId).stream()
                .filter(s -> s.ref().equals(ref))
                .findFirst()
                .orElse(null);
    }

    List<Recipient> matchingRecipients(String customerId, String text);

    List<Beneficiary> beneficiaries(String customerId);

    String bankCode(String value);

    String bankName(String code);

    Recipient lookup(String bank, String account);

    long minimumAmount();

    long perTransferLimit();

    long dailyLimit();

    long dailyUsed(String customerId);

    TopupCatalog topupCatalog();

    TopupLimits topupLimits(String customerId);
}
