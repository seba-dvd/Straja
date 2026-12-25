# Keycloak prepared for MySQL, so that it starts in production mode without building itself first (ADR 0013).
FROM quay.io/keycloak/keycloak:26.8.1 AS build
ENV KC_DB=mysql KC_HEALTH_ENABLED=true
RUN /opt/keycloak/bin/kc.sh build

FROM quay.io/keycloak/keycloak:26.8.1
COPY --from=build /opt/keycloak/ /opt/keycloak/
COPY straja-realm.json /opt/keycloak/data/import/
COPY apply-settings.sh /opt/straja/
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
