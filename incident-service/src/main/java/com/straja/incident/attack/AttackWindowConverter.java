package com.straja.incident.attack;

import com.straja.incident.attack.dto.AttackWindow;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Lets {@code ?window=24h} bind to {@link AttackWindow}; an unknown value becomes a 400. */
@Component
public class AttackWindowConverter implements Converter<String, AttackWindow> {

    @Override
    public AttackWindow convert(String source) {
        return AttackWindow.fromLabel(source);
    }
}
