package io.github.connor2110.pipepractice.api.name;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TuneNameRepository extends JpaRepository<TuneNameEntity, Long> {

    /**
     * Names containing the text, ignoring case: those starting with it first, then the rest, each
     * alphabetically. {@code contains} and {@code startsWith} are LIKE patterns, already escaped
     * with backslash by {@link TuneNames}.
     */
    @Query("""
            SELECT n FROM TuneNameEntity n
            WHERE LOWER(n.name) LIKE :contains ESCAPE '\\'
            ORDER BY CASE WHEN LOWER(n.name) LIKE :startsWith ESCAPE '\\' THEN 0 ELSE 1 END, LOWER(n.name), n.type
            """)
    List<TuneNameEntity> search(@Param("contains") String contains, @Param("startsWith") String startsWith,
            Pageable page);
}
