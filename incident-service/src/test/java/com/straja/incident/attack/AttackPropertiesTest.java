package com.straja.incident.attack;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class AttackPropertiesTest {

    /** Compose passes '' while a secret is not set. The service must start then, with the feature off. */
    @ParameterizedTest
    @CsvSource({"'',false", "false,false", "true,true"})
    void anEmptySwitchMeansOff(String value, boolean expected) {
        AttackProperties properties = new Binder(new MapConfigurationPropertySource(Map.of(
                "straja.attacks.ingest-enabled", value, "straja.attacks.enrichment.enabled", value)))
                .bindOrCreate("straja.attacks", AttackProperties.class);

        assertThat(properties.ingestEnabled()).isEqualTo(expected);
        assertThat(properties.enrichment().enabled()).isEqualTo(expected);
    }
}
