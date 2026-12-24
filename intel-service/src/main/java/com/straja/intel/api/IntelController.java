package com.straja.intel.api;

import java.util.Arrays;
import java.util.List;

import com.straja.common.api.PageResponse;
import com.straja.intel.api.dto.IntelStatusResponse;
import com.straja.intel.api.dto.IpReputationResponse;
import com.straja.intel.api.dto.RecentLookupResponse;
import com.straja.intel.domain.IntelSource;
import com.straja.intel.service.ReputationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/intel")
@Tag(name = "Intel", description = "IP reputation from AbuseIPDB, VirusTotal and GeoLite, merged into one risk score")
public class IntelController {

    private final ReputationService reputationService;

    public IntelController(ReputationService reputationService) {
        this.reputationService = reputationService;
    }

    @GetMapping("/status")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Which providers have an API key")
    public IntelStatusResponse status() {
        List<IntelSource> configured = reputationService.configuredSources();
        List<IntelSource> missing = Arrays.stream(IntelSource.values())
                .filter(source -> !configured.contains(source)).toList();
        return new IntelStatusResponse(!configured.isEmpty(), configured, missing);
    }

    @GetMapping("/ip/{ip}")
    @PreAuthorize("hasRole('ANALYST')")
    @Operation(summary = "Risk score of a public IP address",
            description = """
                    Sends the address to every configured provider and uses up their daily quota, so it needs ANALYST. \
                    Results are cached for 24 hours. 422 for a private, reserved or malformed address; these never \
                    leave Straja.""")
    public IpReputationResponse ip(@PathVariable String ip) {
        return IpReputationResponse.from(reputationService.lookup(ip));
    }

    @GetMapping("/lookups")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Addresses looked up so far, latest first")
    public PageResponse<RecentLookupResponse> lookups(@ParameterObject
            @PageableDefault(size = 20, sort = "checkedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(reputationService.recent(pageable), RecentLookupResponse::from);
    }
}
