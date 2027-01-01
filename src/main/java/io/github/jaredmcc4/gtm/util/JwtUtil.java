package io.github.jaredmcc4.gtm.util;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.text.ParseException;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;

@Component
public class JwtUtil {

    /**
     * Utilidades para generar y validar JWT HMAC-SHA256, asi como extraer claims
     * propios del dominio (usuarioId, roles, email). Acepta secretos en Base64,
     * Base64URL o texto plano como ultima alternativa.
     */
    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expiration}")
    private long expiration;

    /**
     * Construye la llave criptografica a partir del secreto configurado.
     *
     * @return llave HMAC-SHA para firmar y verificar
     */
    private SecretKey getSigningKey() {
        return JwtKeyUtils.buildSecretKey(secret);
    }

    /**
     * Delegado de compatibilidad para las pruebas existentes.
     *
     * @param rawSecret secreto configurado
     * @return bytes listos para construir la llave
     */
    private byte[] decodeSecret(String rawSecret) {
        return JwtKeyUtils.decodeSecret(rawSecret);
    }

    /**
     * Genera un token JWT con correo, id de usuario y roles como claims.
     *
     * @param email correo del usuario autenticado
     * @param usuarioId identificador interno del usuario
     * @param roles lista de roles otorgados (se convierte a claim {@code roles})
     * @return token firmado HS256 con expiracion configurada
     */
    public String generarToken(String email, Long usuarioId, List<String> roles) {
        return generarToken(email, usuarioId, roles, new Date(System.currentTimeMillis() + expiration));
    }

    public String generarToken(String email, Long usuarioId, List<String> roles, Date expirationDate) {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(email)
                .claim("usuarioId", usuarioId)
                .claim("roles", roles)
                .issueTime(new Date())
                .expirationTime(expirationDate)
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);

        try {
            jwt.sign(new MACSigner(getSigningKey()));
        } catch (JOSEException ex) {
            throw new IllegalStateException("No se pudo firmar el token", ex);
        }
        return jwt.serialize();
    }

    /**
     * Valida firma, expiracion y que el subject coincida con el email esperado.
     *
     * @param token JWT recibido
     * @param email correo que debe coincidir con el subject
     * @return {@code true} si es integro, vigente y del usuario indicado
     */
    public boolean validarToken(String token, String email) {
        try {
            JWTClaimsSet claims = extraerClaims(token);
            return email.equals(claims.getSubject()) && !isTokenExpired(token);
        } catch (Exception ex) {
            return false;
        }
    }

    /**
     * Indica si la fecha de expiracion del token ya se vencio.
     *
     * @param token JWT recibido
     * @return {@code true} si el token esta expirado
     */
    public boolean isTokenExpired(String token) {
        return extraerExpiration(token).before(new Date());
    }

    /**
     * Extrae y valida todos los claims firmados. Solo admite JWS con HS256, el
     * mismo algoritmo que se emite y que acepta el resource server, y comprueba
     * la vigencia sin margen de reloj.
     *
     * @param token JWT recibido
     * @return claims del token
     * @throws IllegalArgumentException si el token es nulo o vac\u00edo
     * @throws BadJwtException si el formato, la firma o la vigencia no son v\u00e1lidos
     */
    public JWTClaimsSet extraerClaims(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("El token JWT no puede ser vac\u00edo");
        }

        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())
                    || !jwt.verify(new MACVerifier(getSigningKey()))) {
                throw new BadJwtException("Firma del token no v\u00e1lida");
            }

            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date ahora = new Date();
            Date expiracion = claims.getExpirationTime();
            Date validoDesde = claims.getNotBeforeTime();
            if (expiracion != null && ahora.after(expiracion)) {
                throw new BadJwtException("El token ha expirado");
            }
            if (validoDesde != null && ahora.before(validoDesde)) {
                throw new BadJwtException("El token todav\u00eda no es v\u00e1lido");
            }
            return claims;
        } catch (ParseException | JOSEException ex) {
            throw new BadJwtException("Token JWT mal formado", ex);
        }
    }

    /**
     * Obtiene la fecha de expiracion del JWT.
     *
     * @param token JWT recibido
     * @return fecha de expiracion
     */
    public Date extraerExpiration(String token) {
        return extraerClaims(token).getExpirationTime();
    }

    /**
     * Devuelve el subject (correo) o cadena vacia si no existe.
     *
     * @param token JWT recibido
     * @return email contenido en el subject
     */
    public String extraerEmail(String token) {
        String subject = extraerClaims(token).getSubject();
        return subject == null ? "" : subject;
    }

    /**
     * Lee el claim {@code usuarioId} y lo normaliza a {@link Long}.
     *
     * @param token JWT recibido
     * @return identificador del usuario
     * @throws IllegalArgumentException si el claim existe pero su tipo no es soportado
     */
    public Long extraerUsuarioId(String token) {
        Object usuarioIdClaim = extraerClaims(token).getClaim("usuarioId");
        if (usuarioIdClaim instanceof Long) {
            return (Long) usuarioIdClaim;
        } else if (usuarioIdClaim instanceof Integer) {
            return ((Integer) usuarioIdClaim).longValue();
        } else if (usuarioIdClaim instanceof String) {
            return Long.parseLong((String) usuarioIdClaim);
        } else if (usuarioIdClaim instanceof Number) {
            return ((Number) usuarioIdClaim).longValue();
        }
        throw new IllegalArgumentException("Formato de usuarioId no soportado");
    }

    /**
     * Devuelve la lista de roles del claim {@code roles}. Si no hay roles,
     * retorna una lista vacia.
     *
     * @param token JWT recibido
     * @return lista de roles como strings
     */
    @SuppressWarnings("unchecked")
    public List<String> extraerRoles(String token) {
        Object roles = extraerClaims(token).getClaim("roles");
        if (roles instanceof List<?> lista) {
            return lista.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList();
        }
        return Collections.emptyList();
    }
}
