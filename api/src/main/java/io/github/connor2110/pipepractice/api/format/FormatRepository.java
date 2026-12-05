package io.github.connor2110.pipepractice.api.format;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FormatRepository extends JpaRepository<FormatEntity, Long> {

    List<FormatEntity> findAllByOrderById();
}
