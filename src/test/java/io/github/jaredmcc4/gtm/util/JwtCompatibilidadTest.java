package io.github.jaredmcc4.gtm.util;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JWT - compatibilidad de sesiones al cambiar de librer\u00eda")
class JwtCompatibilidadTest {

    // Tokens emitidos con JJWT 0.13.0 por el JwtUtil anterior (secretos solo de prueba, exp en 2100).
    private static final String SECRETO_TEXTO = "gtm-golden-token-secret-for-tests-only-0123456789";
    private static final String SECRETO_BASE64 = "Z3RtLWdvbGRlbi10b2tlbi1iYXNlNjQtc2VjcmV0K2Zvci90ZXN0cy1vbmx5PT4+Pz8/";
    private static final String TOKEN_TEXTO = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJnb2xkZW5AZXhhbXBsZS5jb20iLCJ1c3VhcmlvSWQiOjQyLCJyb2xlcyI6WyJVU0VSIiwiQURNSU4iXSwiaWF0IjoxNzk4ODQ0NTAwLCJleHAiOjQxMDI0NDQ4MDB9.ouAydb6vs17TQVBIVNFQLIKUGJMC_kJWXTXAy8je-ZM";
    private static final String TOKEN_BASE64 = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJnb2xkZW5AZXhhbXBsZS5jb20iLCJ1c3VhcmlvSWQiOjQyLCJyb2xlcyI6WyJVU0VSIiwiQURNSU4iXSwiaWF0IjoxNzk4ODQ0NTAxLCJleHAiOjQxMDI0NDQ4MDB9.04r9fuz_z-sThtCEqve_oTisDywGms4TR_QDqy1o0OM";

    private static JwtUtil jwtUtil(String secreto) {
        JwtUtil util = new JwtUtil();
        ReflectionTestUtils.setField(util, "secret", secreto);
        ReflectionTestUtils.setField(util, "expiration", 3_600_000L);
        return util;
    }

    @ParameterizedTest
    @CsvSource({SECRETO_TEXTO + "," + TOKEN_TEXTO, SECRETO_BASE64 + "," + TOKEN_BASE64})
    @DisplayName("acepta los tokens ya emitidos, en la aplicaci\u00f3n y en el resource server")
    void aceptaTokensAnteriores(String secreto, String token) {
        JwtUtil util = jwtUtil(secreto);

        assertThat(util.validarToken(token, "golden@example.com")).isTrue();
        assertThat(util.extraerUsuarioId(token)).isEqualTo(42L);
        assertThat(util.extraerRoles(token)).containsExactly("USER", "ADMIN");
        assertThat(util.extraerExpiration(token).toInstant()).isEqualTo(Instant.ofEpochSecond(4_102_444_800L));

        Jwt jwt = NimbusJwtDecoder.withSecretKey(JwtKeyUtils.buildSecretKey(secreto))
                .macAlgorithm(MacAlgorithm.HS256)
                .build()
                .decode(token);
        assertThat(jwt.getSubject()).isEqualTo("golden@example.com");
    }

    @Test
    @DisplayName("emite la misma cabecera y los mismos claims que antes")
    void mismaForma() throws ParseException {
        String token = jwtUtil(SECRETO_TEXTO).generarToken("golden@example.com", 42L, List.of("USER"));
        SignedJWT jwt = SignedJWT.parse(token);

        assertThat(jwt.getHeader().toJSONObject()).containsOnlyKeys("alg");
        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.HS256);
        assertThat(jwt.getPayload().toJSONObject())
                .containsOnlyKeys("sub", "usuarioId", "roles", "iat", "exp");
    }

    @Test
    @DisplayName("solo acepta HS256 firmado: ni sin firma, ni otro algoritmo, ni firma ajena")
    void rechazaOtrosFormatos() throws JOSEException {
        JwtUtil util = jwtUtil(SECRETO_BASE64 + SECRETO_BASE64);
        JWTClaimsSet claims = new JWTClaimsSet.Builder().subject("golden@example.com").build();

        SignedJWT otroAlgoritmo = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), claims);
        otroAlgoritmo.sign(new MACSigner(JwtKeyUtils.decodeSecret(SECRETO_BASE64 + SECRETO_BASE64)));

        for (String token : List.of(new PlainJWT(claims).serialize(), otroAlgoritmo.serialize(), TOKEN_TEXTO)) {
            assertThatThrownBy(() -> util.extraerClaims(token)).isInstanceOf(RuntimeException.class);
        }
    }

    @Test
    @DisplayName("rechaza tokens vencidos o que todav\u00eda no son v\u00e1lidos, sin margen de reloj")
    void rechazaFueraDeVigencia() throws JOSEException {
        JwtUtil util = jwtUtil(SECRETO_TEXTO);
        Instant ahora = Instant.now();

        for (JWTClaimsSet claims : List.of(
                new JWTClaimsSet.Builder().expirationTime(Date.from(ahora.minusSeconds(5))).build(),
                new JWTClaimsSet.Builder().notBeforeTime(Date.from(ahora.plusSeconds(30))).build())) {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(JwtKeyUtils.decodeSecret(SECRETO_TEXTO)));

            assertThatThrownBy(() -> util.extraerClaims(jwt.serialize())).isInstanceOf(RuntimeException.class);
        }
    }

    @Test
    @DisplayName("el analizador de JJWT ya no viaja en la aplicaci\u00f3n")
    void sinAnalizadorJjwt() {
        assertThatThrownBy(() -> Class.forName("io.jsonwebtoken.impl.DefaultJwtParser"))
                .isInstanceOf(ClassNotFoundException.class);
    }
}