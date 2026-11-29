package vn.sacompay.chat.banking;

import java.util.List;
import vn.sacompay.chat.model.SourceAccountOption;
import vn.sacompay.chat.topup.TopupCatalog;
import vn.sacompay.chat.topup.TopupLimits;

/** Business data required by Chat, independent of demo fixtures and upstream JSON. */
public interface BankingData {
    List<SourceAccountOption> sources(String owner);

    default SourceAccountOption source(String owner, String ref) {
        return sources(owner).stream().filter(s -> s.ref().equals(ref)).findFirst().orElse(null);
    }

    List<Recipient> matchingRecipients(String owner, String text);

    String bankCode(String value);

    String bankName(String code);

    Recipient lookup(String bank, String account);

    long minimumAmount();

    long perTransferLimit();

    long dailyLimit();

    long dailyUsed(String owner);

    TopupCatalog topupCatalog();

    TopupLimits topupLimits(String owner);
}
