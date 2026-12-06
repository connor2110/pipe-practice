package io.github.connor2110.pipepractice.api.account;

import java.util.Map;
import org.hibernate.cfg.MultiTenancySettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

/**
 * Tells Hibernate whose rows to use: every entity with an {@code @TenantId} account column is read,
 * changed and deleted only for {@link CurrentAccount}, and a new one is saved with it. A request
 * can't see or change another piper's tunes, sets, plans, log or settings, even by id.
 */
@Component
class AccountScope implements CurrentTenantIdentifierResolver<Long>, HibernatePropertiesCustomizer {

    private final CurrentAccount current;

    AccountScope(CurrentAccount current) {
        this.current = current;
    }

    @Override
    public Long resolveCurrentTenantIdentifier() {
        return current.id();
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }

    @Override
    public void customize(Map<String, Object> hibernateProperties) {
        hibernateProperties.put(MultiTenancySettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}
