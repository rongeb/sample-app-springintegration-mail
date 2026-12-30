package org.rongeb.poc.springintegration.mail;

import com.icegreen.greenmail.user.GreenMailUser;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Starts the real application against in-memory IMAPS and POP3S servers.
 */
@SpringBootTest
@DirtiesContext
class SampleAppSpringIntegrationMailTests {

	private static final String PASSWORD = "pw";

	private static final String KEYSTORE_PASSWORD = "changeit";

	@TempDir
	static Path outputDir;

	@TempDir
	static Path keyStoreDir;

	private static GreenMail mailServer;

	private static SSLContext originalSslContext;

	@DynamicPropertySource
	static void mailProperties(DynamicPropertyRegistry registry) throws Exception {
		useLocalhostCertificate();
		mailServer = new GreenMail(new ServerSetup[] {
				new ServerSetup(0, "localhost", ServerSetup.PROTOCOL_IMAPS),
				new ServerSetup(0, "localhost", ServerSetup.PROTOCOL_POP3S) });
		mailServer.start();
		registerAccount(registry, "first", "imap-one", mailServer.getImaps().getPort());
		registerAccount(registry, "second", "imap-two", mailServer.getImaps().getPort());
		registerAccount(registry, "third", "pop3", mailServer.getPop3s().getPort());
		registry.add("output.dir", outputDir::toString);
		registry.add("is.mail.debug", () -> "false");
	}

	@AfterAll
	static void stopMailServer() {
		mailServer.stop();
		SSLContext.setDefault(originalSslContext);
		System.clearProperty("greenmail.tls.keystore.file");
		System.clearProperty("greenmail.tls.keystore.password");
	}

	@Test
	void contextLoads() {
	}

	@ParameterizedTest
	@CsvSource({ "imap-one", "imap-two" })
	void savesTheAttachmentOfAnImapMailAndDeletesTheMail(String login) throws Exception {
		GreenMailUser user = mailServer.getUserManager().getUser(login);

		user.deliver(mailWithAttachment(login + ".txt", "content for " + login));

		await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
			assertThat(savedFiles(login + "_")).singleElement()
					.satisfies(file -> assertThat(file).hasContent("content for " + login));
			assertThat(mailServer.getManagers().getImapHostManager().getInbox(user).getMessageCount()).isZero();
		});
	}

	@Test
	void savesTheAttachmentOfAPop3Mail() throws Exception {
		mailServer.getUserManager().getUser("pop3").deliver(mailWithAttachment("pop3.txt", "content for pop3"));

		await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(savedFiles("pop3_"))
				.isNotEmpty()
				.allSatisfy(file -> assertThat(file).hasContent("content for pop3")));
	}

	private static void registerAccount(DynamicPropertyRegistry registry, String prefix, String login, int port) {
		mailServer.setUser(login, PASSWORD);
		registry.add(prefix + ".email.host", () -> "localhost");
		registry.add(prefix + ".email.server.port", () -> port);
		registry.add(prefix + ".email.user.credential", () -> login);
		registry.add(prefix + ".email.user.pwd", () -> PASSWORD);
		registry.add(prefix + ".email.polling.delay", () -> 500);
	}

	/**
	 * Generates a self-signed certificate for localhost, used by GreenMail and trusted by the JVM default SSL context
	 * on which the application relies.
	 */
	private static void useLocalhostCertificate() throws Exception {
		Path keyStoreFile = keyStoreDir.resolve("localhost.p12");
		Process keytool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
				"-genkeypair", "-alias", "localhost", "-keyalg", "RSA", "-dname", "CN=localhost",
				"-ext", "SAN=dns:localhost", "-storetype", "PKCS12", "-storepass", KEYSTORE_PASSWORD,
				"-keystore", keyStoreFile.toString())
				.redirectErrorStream(true)
				.redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.start();
		assertThat(keytool.waitFor()).as("keytool exit code").isZero();
		System.setProperty("greenmail.tls.keystore.file", keyStoreFile.toString());
		System.setProperty("greenmail.tls.keystore.password", KEYSTORE_PASSWORD);

		KeyStore keyStore = KeyStore.getInstance(keyStoreFile.toFile(), KEYSTORE_PASSWORD.toCharArray());
		KeyStore trustStore = KeyStore.getInstance("PKCS12");
		trustStore.load(null, null);
		trustStore.setCertificateEntry("localhost", keyStore.getCertificate("localhost"));
		TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
		factory.init(trustStore);
		SSLContext context = SSLContext.getInstance("TLS");
		context.init(null, factory.getTrustManagers(), null);
		originalSslContext = SSLContext.getDefault();
		SSLContext.setDefault(context);
	}

	private static MimeMessage mailWithAttachment(String filename, String content) throws Exception {
		MimeBodyPart body = new MimeBodyPart();
		body.setText("See attachment");
		MimeBodyPart attachment = new MimeBodyPart();
		attachment.setText(content);
		attachment.setFileName(filename);
		attachment.setDisposition(Part.ATTACHMENT);
		MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
		message.setFrom("sender@example.com");
		message.setRecipients(jakarta.mail.Message.RecipientType.TO, "recipient@example.com");
		message.setSubject("Test");
		message.setContent(new MimeMultipart("mixed", body, attachment));
		message.saveChanges();
		return message;
	}

	private static List<Path> savedFiles(String prefix) {
		try (Stream<Path> files = Files.list(outputDir)) {
			return files.filter(file -> file.getFileName().toString().startsWith(prefix)).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
