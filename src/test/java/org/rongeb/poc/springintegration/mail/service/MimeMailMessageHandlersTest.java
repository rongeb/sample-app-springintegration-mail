package org.rongeb.poc.springintegration.mail.service;

import jakarta.mail.Flags;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.integration.IntegrationMessageHeaderAccessor;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.io.Closeable;
import java.io.IOException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MimeMailMessageHandlersTest {

    @Mock
    private MimeMessageProcessor processor;

    @Mock
    private Closeable folder;

    @InjectMocks
    private MimeMailMessageImap4Handler imapHandler;

    @InjectMocks
    private MimeMailMessagePop3Handler pop3Handler;

    private final MimeMessage mail = new MimeMessage(Session.getInstance(new Properties()));

    @Test
    void imapHandlerProcessesTheMailBeforeClosingTheFolder() throws Exception {
        imapHandler.handleMessage(messageWithFolder());

        InOrder order = inOrder(processor, folder);
        order.verify(processor).extractAndProcessMessage(mail);
        order.verify(folder).close();
    }

    @Test
    void imapHandlerIgnoresFolderCloseErrors() throws Exception {
        doThrow(new IOException("close failed")).when(folder).close();

        assertThatCode(() -> imapHandler.handleMessage(messageWithFolder())).doesNotThrowAnyException();
    }

    @Test
    void imapHandlerAcceptsAMessageWithoutFolder() {
        imapHandler.handleMessage(MessageBuilder.withPayload(mail).build());

        verify(processor).extractAndProcessMessage(mail);
    }

    @Test
    void pop3HandlerMarksTheMailAsSeenAndDeletedThenClosesTheFolder() throws Exception {
        pop3Handler.handleMessage(messageWithFolder());

        InOrder order = inOrder(processor, folder);
        order.verify(processor).extractAndProcessMessage(mail);
        order.verify(folder).close();
        assertThat(mail.isSet(Flags.Flag.SEEN)).isTrue();
        assertThat(mail.isSet(Flags.Flag.DELETED)).isTrue();
    }

    private Message<MimeMessage> messageWithFolder() {
        return MessageBuilder.withPayload(mail)
                .setHeader(IntegrationMessageHeaderAccessor.CLOSEABLE_RESOURCE, folder)
                .build();
    }
}
