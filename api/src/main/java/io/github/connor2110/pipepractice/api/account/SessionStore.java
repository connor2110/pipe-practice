package io.github.connor2110.pipepractice.api.account;

import jakarta.persistence.EntityManagerFactory;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.session.jdbc.config.annotation.SpringSessionTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * The transactions for signed-in sessions (V17, Spring Session JDBC), kept apart from Hibernate's.
 *
 * <p>Reading a session in Hibernate's own transaction looped. The transaction opened a Hibernate
 * session, which asked whose data it was (AccountScope); answering read the signed-in piper from the
 * session, which opened another transaction, and so on until the stack ran out. That happened on the
 * first request after every sign-in (6 Dec 2026, the live site's 503). Sessions are plain SQL, so
 * they get a plain JDBC transaction manager, which never opens Hibernate.
 *
 * <p>A second transaction manager means Spring Boot no longer makes its JPA one, so it's declared
 * here too, as the one everything else uses (@Transactional, Spring Data).
 */
@Configuration
class SessionStore {

    @Bean
    @Primary
    PlatformTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    @Bean
    @SpringSessionTransactionManager
    PlatformTransactionManager sessionTransactionManager(DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }
}
