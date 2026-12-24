package com.straja.intel.api.dto;

import java.util.List;

import com.straja.intel.domain.IntelSource;

/** @param lookupsAvailable true when at least one provider has a key */
public record IntelStatusResponse(boolean lookupsAvailable, List<IntelSource> configured, List<IntelSource> missing) {
}
