package io.github.connor2110.pipepractice.api.settings;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SettingsRepository extends JpaRepository<SettingsEntity, Long> {

    /**
     * The current account's settings (one row each, scoped by AccountScope), made with the
     * defaults the first time a new account needs them. Call it in a transaction that can write.
     */
    default SettingsEntity current() {
        return findAll().stream().findFirst().orElseGet(() -> save(new SettingsEntity()));
    }
}
