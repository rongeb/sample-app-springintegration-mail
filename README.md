# Sample application: receiving emails with Spring Integration

**Spring Boot 2.6.12 · Spring Integration 5.5.15 · Java 11**

A starting point for developers who need to receive emails with Spring Integration. It polls two IMAP mailboxes and one POP3 mailbox, extracts sender, recipients, subject, body and attachments, and saves the attachments to disk.

**Legacy branch.** Spring Boot 2.6 no longer receives open-source fixes. It is kept as the original version of the sample; do not start a new project from it.

## Branches

| Branch | Spring Boot | Spring Integration | Java |
|---|---|---|---|
| [`master`](https://github.com/rongeb/sample-app-springintegration-mail/tree/master) | 4.2.1 | 7.2.1 | 21 |
| [`spring-boot-3.5-spring-integration-6.5`](https://github.com/rongeb/sample-app-springintegration-mail/tree/spring-boot-3.5-spring-integration-6.5) | 3.5.16 | 6.5.10 | 21 |
| [`spring-boot-2.6-spring-integration-5.5`](https://github.com/rongeb/sample-app-springintegration-mail/tree/spring-boot-2.6-spring-integration-5.5) (this branch) | 2.6.12 | 5.5.15 | 11 |

## Stack

- Spring Boot 2.6.12 (Spring Framework 5.3), `spring-boot-starter-web`
- Spring Integration 5.5.15, mail module (`org.springframework.integration.mail`)
- JavaMail 1.6.2 (`javax.mail.*`)
- jsoup, commons-io, commons-lang3
- Tests: JUnit 5/Jupiter, GreenMail

## Prerequisites

- JDK 11 or later (also builds with JDK 21)
- Maven (the project has no Maven wrapper)

## Configuration

> **Warning:** the application deletes the mails it reads. Use test mailboxes.

All settings are in `src/main/resources/application.properties`. The values are empty and **the application does not start until they are filled in**.

| Property | Description |
|---|---|
| `output.dir` | Existing folder where attachments are saved. Do not leave it empty: files would be written at the root of the drive. |
| `first.email.*` | First IMAP mailbox |
| `second.email.*` | Second IMAP mailbox |
| `third.email.*` | POP3 mailbox |
| `*.email.host`, `*.email.server.port` | Server name and TLS port (usually 993 for IMAP, 995 for POP3) |
| `*.email.user.credential`, `*.email.user.pwd` | Login and password |
| `*.email.polling.delay` | IMAP polling delay in milliseconds. `third.email.polling.delay` is not used: POP3 is polled every 5000 ms. |
| `mail.debug`, `is.mail.debug` | Name and value of the mail protocol trace property. Set `is.mail.debug=false` to silence the trace. |

For the IMAP accounts, the login is URL-encoded by the application but the password is not: encode special characters such as `@`, `:` or `/` yourself.

Do not commit credentials. Spring Boot also reads them from environment variables, for example `FIRST_EMAIL_HOST` or `FIRST_EMAIL_USER_PWD`, or from an `application.properties` file placed in the folder you start the application from.

## Build and run

```bash
mvn clean package -DskipTests
mvn spring-boot:run
# or
java -jar target/sample-app-springintegration-mail-0.0.1-SNAPSHOT.jar
```

The web starter opens port 8080, but the application exposes no endpoint of its own.

## How it works

```
IMAP 1 -> imapChannelOne -> MimeMailMessageImap4Handler -+
IMAP 2 -> imapChannelTwo -> MimeMailMessageImap4Handler -+-> MimeMessageProcessor -> output.dir
POP3   -> pop3Channel    -> MimeMailMessagePop3Handler  -+
```

| Class (under `org.rongeb.poc.springintegration.mail`) | Role |
|---|---|
| `config/EmailIntegrationFlowConfig` | Mail receivers, channels, handlers and TLS properties |
| `config/searchtermstrategy/UnreadSearchTermStrategy` | Selects new mails: recent, and not seen, answered or deleted, according to the flags the server supports |
| `service/MimeMailMessage*Handler` | Passes each mail to the processor, then closes the folder |
| `service/MimeMessageProcessor` | Reads headers and body, saves attachments |
| `dto/` | `MailMessageDto`, `AttachmentDto` |

To add your business logic, start from `doWhateverYouWant` in `MimeMessageProcessor`, which currently only logs the attachments.

The IMAP channels are `QueueChannel`s, consumed after the poll that received the mail. A later poll can close the folder before the mail is read; the newer branches use `DirectChannel`s to avoid this.

## Tests

```bash
mvn test
```

GreenMail provides in-memory mail servers, so no mail account is needed. There are 3 tests:

- `EmailIntegrationFlowConfigTest` (2 tests, pass): IMAP and POP3 reception with its own test configuration. It needs local ports 3143 and 3110.
- `SampleAppSpringIntegrationMailTests.contextLoads` (**fails** as shipped): the context cannot start while the properties are empty.

The newer branches have a wider test suite.

## TLS

JavaMail 1.6 does not check by default that the server certificate matches the host name. Enable `mail.imap.ssl.checkserveridentity` and `mail.pop3.ssl.checkserveridentity` in `EmailIntegrationFlowConfig` for real use.

## Known limitations

- POP3 mails are not actually deleted: they stay in the mailbox and are processed again at every poll.
- A processing error is only logged; an IMAP mail is still deleted afterwards, so it can be lost. On Windows, an attachment whose name contains `:` is enough to cause this.
- When the body is in a nested multipart, the content of a text attachment can be appended to the body.
- The console date pattern in `logback-spring.xml` is malformed (missing `-` before the default value).
