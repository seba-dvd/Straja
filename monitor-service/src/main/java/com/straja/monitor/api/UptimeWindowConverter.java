package com.straja.monitor.api;

import com.straja.monitor.api.dto.UptimeWindow;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Lets {@code ?window=24h} bind to {@link UptimeWindow}; an unknown value becomes a 400. */
@Component
public class UptimeWindowConverter implements Converter<String, UptimeWindow> {

    @Override
    public UptimeWindow convert(String source) {
        return UptimeWindow.fromLabel(source);
    }
}
