package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsualLengthRepository extends JpaRepository<UsualLengthEntity, TuneType> {
}
