package org.rongeb.poc.springintegration.mail.service;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rongeb.poc.springintegration.mail.dto.AttachmentDto;
import org.rongeb.poc.springintegration.mail.dto.MailMessageDto;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class MimeMessageProcessorTest {

    @TempDir
    private Path outputDir;

    private MimeMessageProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new MimeMessageProcessor();
        ReflectionTestUtils.setField(processor, "outputDir", outputDir.toString());
    }

    @Test
    void extractsHeadersAndPlainTextBody() throws Exception {
        MimeMessage message = newMessage();
        message.setRecipients(Message.RecipientType.TO, "to1@example.com, to2@example.com");
        message.setRecipients(Message.RecipientType.CC, "cc@example.com");
        message.setRecipients(Message.RecipientType.BCC, "bcc@example.com");
        message.setText("Hello");

        MailMessageDto dto = processor.extractMessage(received(message));

        assertThat(dto.getMessageId()).isNotBlank();
        assertThat(dto.getRaw()).contains("Subject: Test subject");
        assertThat(dto.getSender()).isEqualTo("Sender <sender@example.com>");
        assertThat(dto.getSubject()).isEqualTo("Test subject");
        assertThat(dto.getRecipientsToSet()).containsExactlyInAnyOrder("to1@example.com", "to2@example.com");
        assertThat(dto.getRecipientsCcSet()).containsExactly("cc@example.com");
        assertThat(dto.getRecipientsBccSet()).containsExactly("bcc@example.com");
        assertThat(dto.getBody()).isEqualTo("Hello");
        assertThat(dto.getAttachments()).isEmpty();
    }

    @Test
    void stripsMarkupFromHtmlBody() throws Exception {
        MimeMessage message = newMessage();
        message.setContent("<html><body><p>Hello <b>world</b></p></body></html>", "text/html");

        assertThat(processor.extractMessage(received(message)).getBody()).isEqualTo("Hello world");
    }

    @Test
    void usesOnlyThePlainTextPartOfAMultipartAlternative() throws Exception {
        MimeMessage message = newMessage();
        message.setContent(alternative("plain version", "<p>html version</p>"));

        assertThat(processor.extractMessage(received(message)).getBody().strip()).isEqualTo("plain version");
    }

    @Test
    void readsTheBodyOfANestedMultipartAndSavesTheAttachment() throws Exception {
        MimeBodyPart body = new MimeBodyPart();
        body.setContent(alternative("nested text", "<p>nested html</p>"));
        MimeMessage message = newMessage();
        message.setContent(new MimeMultipart("mixed", body, attachment("report.txt", "content")));

        MailMessageDto dto = processor.extractMessage(received(message));

        assertThat(dto.getBody().strip()).isEqualTo("nested text");
        assertThat(dto.getAttachments()).hasSize(1);
        AttachmentDto attachment = dto.getAttachments().get(0);
        assertThat(attachment.getExtension()).isEqualTo("txt");
        assertThat(attachment.getFilename())
                .startsWith("report_" + attachment.getUuid())
                .endsWith(".txt");
        assertThat(Path.of(attachment.getPath())).hasParent(outputDir).hasContent("content");
    }

    @Test
    void keepsAttachmentsWithUnsafeNamesInsideTheOutputDirectory() throws Exception {
        MimeMessage message = newMessage();
        message.setContent(new MimeMultipart("mixed", attachment("../a*b?.txt", "content")));

        AttachmentDto attachment = processor.extractMessage(received(message)).getAttachments().get(0);

        assertThat(attachment.getFilename()).doesNotContain("/", "\\", "*", "?");
        assertThat(outputDir.resolve(attachment.getFilename())).hasContent("content");
    }

    @Test
    void doesNotPropagateExtractionErrors() throws Exception {
        MimeMessage message = mock(MimeMessage.class);
        doThrow(new MessagingException("unreadable")).when(message).writeTo(any());

        assertThatCode(() -> processor.extractAndProcessMessage(message)).doesNotThrowAnyException();
    }

    private static MimeMessage newMessage() throws MessagingException {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        message.setFrom("Sender <sender@example.com>");
        message.setSubject("Test subject");
        return message;
    }

    /** Serializes then parses the message, as if it came from a mail server. */
    private static MimeMessage received(MimeMessage message) throws MessagingException, IOException {
        message.saveChanges();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        message.writeTo(out);
        return new MimeMessage(message.getSession(), new ByteArrayInputStream(out.toByteArray()));
    }

    private static MimeMultipart alternative(String text, String html) throws MessagingException {
        MimeBodyPart textPart = new MimeBodyPart();
        textPart.setText(text);
        MimeBodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(html, "text/html");
        return new MimeMultipart("alternative", textPart, htmlPart);
    }

    private static MimeBodyPart attachment(String filename, String content) throws MessagingException {
        MimeBodyPart part = new MimeBodyPart();
        part.setContent(content.getBytes(StandardCharsets.UTF_8), "application/octet-stream");
        part.setFileName(filename);
        part.setDisposition(Part.ATTACHMENT);
        return part;
    }
}
