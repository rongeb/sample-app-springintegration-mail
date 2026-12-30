package org.rongeb.poc.springintegration.mail.config;

import org.rongeb.poc.springintegration.mail.config.searchtermstrategy.UnreadSearchTermStrategy;
import org.rongeb.poc.springintegration.mail.service.MimeMailMessageImap4Handler;
import org.rongeb.poc.springintegration.mail.service.MimeMailMessagePop3Handler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.annotation.InboundChannelAdapter;
import org.springframework.integration.annotation.Poller;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.config.EnableIntegration;
import org.springframework.integration.core.MessageSource;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.mail.inbound.MailReceivingMessageSource;
import org.springframework.integration.mail.inbound.Pop3MailReceiver;
import org.springframework.integration.mail.dsl.Mail;
import org.springframework.integration.mail.support.DefaultMailHeaderMapper;
import org.springframework.integration.mapping.HeaderMapper;
import org.springframework.messaging.MessageChannel;

import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Properties;

@Configuration
@EnableIntegration
public class EmailIntegrationFlowConfig {

    Logger log = LoggerFactory.getLogger(EmailIntegrationFlowConfig.class);

    @Autowired
    private UnreadSearchTermStrategy unreadSearchTermStrategy;

    @Value("${mail.debug}")
    private String MAIL_DEBUG;

    @Value("${is.mail.debug}")
    private String IS_MAIL_DEBUG = "true";

    @Value("${first.email.server.port}")
    private int IMAP_PORT;

    @Value("${first.email.user.credential}")
    private String IMAP_CREDENTIAL_USER;

    @Value("${first.email.user.pwd}")
    private String IMAP_CREDENTIAL_PWD;

    @Value("${first.email.host}")
    private String IMAP_HOST;

    @Value("${first.email.polling.delay}")
    private int IMAP_POLL_DELAY;


    @Value("${second.email.server.port}")
    private int IMAP_PORT_2;

    @Value("${second.email.user.credential}")
    private String IMAP_CREDENTIAL_USER_2;

    @Value("${second.email.user.pwd}")
    private String IMAP_CREDENTIAL_PWD_2;

    @Value("${second.email.host}")
    private String IMAP_HOST_2;

    @Value("${second.email.polling.delay}")
    private int IMAP_POLL_DELAY_2;


    @Value("${third.email.server.port}")
    private int POP_PORT;

    @Value("${third.email.user.credential}")
    private String POP_CREDENTIAL_USER;

    @Value("${third.email.user.pwd}")
    private String POP_CREDENTIAL_PWD;

    @Value("${third.email.host}")
    private String POP_HOST;

    private Properties imap4JavaMailProperties() {
        Properties javaMailProperties = new Properties();

        javaMailProperties.setProperty("mail.imap.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
        javaMailProperties.setProperty("mail.imap.socketFactory.fallback", "false");
        javaMailProperties.setProperty("mail.store.protocol", "imaps");
        javaMailProperties.setProperty(MAIL_DEBUG, IS_MAIL_DEBUG);

        return javaMailProperties;
    }

    /*
     * Direct channels: a mail must be handled before the next poll, because a poll that finds
     * no new mail closes the folder shared with the mails already received.
     */
    @Bean
    public MessageChannel imapChannelOne() {
        return new DirectChannel();
    }

    @Bean
    public MessageChannel imapChannelTwo() {
        return new DirectChannel();
    }

    @Bean
    public IntegrationFlow imapMailFlowOne() throws UnsupportedEncodingException {

        return IntegrationFlow
                .from(Mail.imapInboundAdapter("imap://" + URLEncoder.encode(IMAP_CREDENTIAL_USER, "UTF-8") + ":" + IMAP_CREDENTIAL_PWD + "@" + IMAP_HOST + ":" + IMAP_PORT + "/INBOX")
                        .searchTermStrategy(unreadSearchTermStrategy)
                        .userFlag("pocImapMailFlowOne")
                        .shouldMarkMessagesAsRead(true)
                        .shouldDeleteMessages(true)
                        .maxFetchSize(1)
                        .autoCloseFolder(false)
                        .javaMailProperties(imap4JavaMailProperties()), e -> e.autoStartup(true)
                        .poller(p -> p.fixedDelay(IMAP_POLL_DELAY)))
                .channel(imapChannelOne())
                .get();
    }

    @Bean
    public IntegrationFlow imapMailFlowTwo() throws UnsupportedEncodingException {

        return IntegrationFlow
                .from(Mail.imapInboundAdapter("imap://" + URLEncoder.encode(IMAP_CREDENTIAL_USER_2, "UTF-8") + ":" + IMAP_CREDENTIAL_PWD_2 + "@" + IMAP_HOST_2 + ":" + IMAP_PORT_2 + "/INBOX")
                        .searchTermStrategy(unreadSearchTermStrategy)
                        .userFlag("pocImapMailFlowTwo")
                        .shouldMarkMessagesAsRead(true)
                        .shouldDeleteMessages(true)
                        .autoCloseFolder(false)
                        .maxFetchSize(1)
                        .javaMailProperties(imap4JavaMailProperties()), e -> e.autoStartup(true)
                        .poller(p -> p.fixedDelay(IMAP_POLL_DELAY_2)))
                .channel(imapChannelTwo())
                .get();
    }

    @Bean
    public HeaderMapper<MimeMessage> mailHeaderMapper() {
        return new DefaultMailHeaderMapper();
    }

    @ServiceActivator(inputChannel = "imapChannelOne")
    @Bean
    public MimeMailMessageImap4Handler imapHandlerOne() {
        return new MimeMailMessageImap4Handler();
    }

    @ServiceActivator(inputChannel = "imapChannelTwo")
    @Bean
    public MimeMailMessageImap4Handler imapHandlerTwo() {
        return new MimeMailMessageImap4Handler();
    }


    @Bean
    public MessageChannel pop3Channel() {
        return new DirectChannel();
    }

    private Properties pop3JavaMailProperties() {
        Properties javaMailProperties = new Properties();

        javaMailProperties.setProperty("mail.pop3.socketFactory.fallback", "false");
        javaMailProperties.setProperty(MAIL_DEBUG, IS_MAIL_DEBUG);
        javaMailProperties.put("mail.pop3.ssl.enable", true);
        javaMailProperties.setProperty("mail.pop3.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
        javaMailProperties.setProperty("mail.pop3.socketFactory.port", String.valueOf(POP_PORT));
        return javaMailProperties;
    }

    @Bean
    @InboundChannelAdapter(value = "pop3Channel", poller = @Poller(fixedDelay = "5000"))
    public MessageSource<Object> pop3MailReceiver() {
        Pop3MailReceiver receiver = new Pop3MailReceiver(POP_HOST, POP_PORT, POP_CREDENTIAL_USER, POP_CREDENTIAL_PWD);
        receiver.setJavaMailProperties(pop3JavaMailProperties());
        receiver.setShouldDeleteMessages(true);
        receiver.setAutoCloseFolder(false);
        receiver.setMaxFetchSize(1);
        var source = new MailReceivingMessageSource(receiver);
        return source;
    }

    @ServiceActivator(inputChannel = "pop3Channel")
    @Bean
    public MimeMailMessagePop3Handler pop3Handler() {
        return new MimeMailMessagePop3Handler();
    }
}



