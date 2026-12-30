##### **Sample application for using Spring Integration and emails**

The purpose of this project is to help developers who need to start a project with spring integration for receiving emails.

It offers a way to poll and receive emails from a pop3 and a imap4 servers.

It shows how to get informations (from, to, subject, body, attachments...) from an email.

Built with Spring Boot 3.5 and Java 21. Fill in `src/main/resources/application.properties` before starting the application.

Run the tests with `mvn verify`; they use in-memory mail servers (GreenMail), so no mail account is needed.

Of course, you can improve the code and customize it to fit your needs.

