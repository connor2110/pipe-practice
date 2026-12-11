package io.github.connor2110.pipepractice.api.name;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Reading a tune-name file. All the names are made up. */
class TuneNameImportTest {

    @Test
    void readsNamesAndTypesWithQuotedCommas() {
        TuneNameImport.Read read = TuneNameImport.read("""
                name,type
                Made-up March,MARCH_2_4
                "Farewell to Somewhere, The",MARCH_4_4
                "A ""Quoted"" Reel",REEL
                Twelve Eight Tune,MARCH_12_8
                """);

        assertThat(read.names()).containsExactly(
                new TuneNames.Suggestion("Made-up March", TuneType.MARCH_2_4),
                new TuneNames.Suggestion("Farewell to Somewhere, The", TuneType.MARCH_4_4),
                new TuneNames.Suggestion("A \"Quoted\" Reel", TuneType.REEL),
                new TuneNames.Suggestion("Twelve Eight Tune", TuneType.MARCH_12_8));
        assertThat(read.skipped()).isZero();
    }

    @Test
    void skipsRowsItCannotUseAndCountsThem() {
        TuneNameImport.Read read = TuneNameImport.read("﻿name,type\r\n"
                + "A Hymn,HYMN\r\n"
                + ",REEL\r\n"
                + "No Type\r\n"
                + "x".repeat(201) + ",JIG_6_8\r\n"
                + "Fine Jig,JIG_6_8\r\n"
                + "\r\n");

        assertThat(read.names()).containsExactly(new TuneNames.Suggestion("Fine Jig", TuneType.JIG_6_8));
        assertThat(read.skipped()).isEqualTo(4);
    }

    @Test
    void needsTheHeaderRow() {
        assertThatThrownBy(() -> TuneNameImport.read("Made-up March,MARCH_2_4\n"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("name,type");
    }

    @Test
    void aQuotedFieldMayHoldALineBreak() {
        assertThat(TuneNameImport.rows("a,\"b\nc\"\nd,e")).isEqualTo(List.of(List.of("a", "b\nc"), List.of("d", "e")));
    }

    @Test
    void aJigFromBeforeTheSplitIsA68Jig() {
        // Builder note 37: the private file says JIG. Skipped, the import would then remove every
        // catalogue jig as no longer in the file.
        TuneNameImport.Read read = TuneNameImport.read("""
                name,type
                Made-up Jig,JIG
                Made-up Slip,JIG_9_8
                """);
        assertThat(read.names()).containsExactly(new TuneNames.Suggestion("Made-up Jig", TuneType.JIG_6_8),
                new TuneNames.Suggestion("Made-up Slip", TuneType.JIG_9_8));
        assertThat(read.skipped()).isZero();
    }
}
