package org.rongeb.poc.springintegration.mail.config.searchtermstrategy;

import jakarta.mail.Flags;
import jakarta.mail.Flags.Flag;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.search.SearchTerm;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Properties;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class UnreadSearchTermStrategyTest {

    private final UnreadSearchTermStrategy strategy = new UnreadSearchTermStrategy();

    @Test
    void returnsNoTermWhenNoFlagIsSupported() {
        assertThat(strategy.generateSearchTerm(null, null)).isNull();
        assertThat(strategy.generateSearchTerm(new Flags(), null)).isNull();
    }

    @Test
    void matchesARecentUnreadMail() throws Exception {
        assertThat(allFlagsTerm().match(mail(Flag.RECENT))).isTrue();
    }

    @Test
    void rejectsAMailThatIsNotRecent() throws Exception {
        assertThat(allFlagsTerm().match(mail())).isFalse();
    }

    @ParameterizedTest
    @MethodSource("excludedFlags")
    void rejectsAnAlreadyHandledMail(Flag flag) throws Exception {
        assertThat(allFlagsTerm().match(mail(Flag.RECENT, flag))).isFalse();
        // Same result when it is the only flag supported by the server
        SearchTerm singleFlagTerm = strategy.generateSearchTerm(new Flags(flag), null);
        assertThat(singleFlagTerm.match(mail(flag))).isFalse();
        assertThat(singleFlagTerm.match(mail())).isTrue();
    }

    static Stream<Flag> excludedFlags() {
        return Stream.of(Flag.ANSWERED, Flag.DELETED, Flag.SEEN);
    }

    private SearchTerm allFlagsTerm() {
        Flags supported = new Flags();
        Stream.of(Flag.RECENT, Flag.ANSWERED, Flag.DELETED, Flag.SEEN).forEach(supported::add);
        return strategy.generateSearchTerm(supported, null);
    }

    private static MimeMessage mail(Flag... flags) throws MessagingException {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        for (Flag flag : flags) {
            message.setFlag(flag, true);
        }
        return message;
    }
}
