package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.config.OAuthProviderProperties;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DisplayName("OAuthProviderClientImpl - PKCE e identidades verificadas")
class OAuthProviderClientImplTest {

    private OAuthProviderProperties.Provider google() {
        var cfg = new OAuthProviderProperties.Provider();
        cfg.setClientId("google-id");
        cfg.setClientSecret("google-secret");
        cfg.setRedirectUri("http://localhost:3000/auth/callback/google");
        cfg.setTokenUri("http://provider.test/token");
        cfg.setUserInfoUri("http://provider.test/userinfo");
        return cfg;
    }

    private OAuthProviderProperties.Provider github() {
        var cfg = new OAuthProviderProperties.Provider();
        cfg.setClientId("github-id");
        cfg.setClientSecret("github-secret");
        cfg.setRedirectUri("http://localhost:3000/auth/callback/github");
        cfg.setTokenUri("http://provider.test/token");
        cfg.setUserInfoUri("http://provider.test/user");
        cfg.setEmailsUri("http://provider.test/emails");
        return cfg;
    }

    @Test
    @DisplayName("Google: envía PKCE y exige correo verificado")
    void deberiaIntercambiarGoogleConPkce() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderClientImpl client = new OAuthProviderClientImpl(builder);

        server.expect(requestTo("http://provider.test/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("code_verifier=verifier-123")))
                .andExpect(content().string(containsString("redirect_uri=http%3A%2F%2Flocalhost%3A3000%2Fauth%2Fcallback%2Fgoogle")))
                .andRespond(withSuccess("{\"access_token\":\"token-google\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://provider.test/userinfo"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer token-google"))
                .andRespond(withSuccess(
                        "{\"sub\":\"g-1\",\"email\":\"Persona@Example.com\",\"email_verified\":true,\"name\":\"Persona\"}",
                        MediaType.APPLICATION_JSON));

        var info = client.intercambiarYObtenInfo(
                OAuthProvider.GOOGLE, google(), "code-1", "http://localhost:3000/auth/callback/google", "verifier-123");

        assertThat(info.email()).isEqualTo("persona@example.com");
        assertThat(info.providerId()).isEqualTo("g-1");
        assertThat(info.displayName()).isEqualTo("Persona");
        server.verify();
    }

    @Test
    @DisplayName("Google: rechaza correo no verificado")
    void deberiaRechazarCorreoGoogleNoVerificado() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderClientImpl client = new OAuthProviderClientImpl(builder);

        server.expect(requestTo("http://provider.test/token"))
                .andRespond(withSuccess("{\"access_token\":\"token-google\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://provider.test/userinfo"))
                .andRespond(withSuccess(
                        "{\"sub\":\"g-2\",\"email\":\"persona@example.com\",\"email_verified\":false}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.intercambiarYObtenInfo(
                OAuthProvider.GOOGLE, google(), "code-1", "http://localhost:3000/auth/callback/google", "verifier-123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("verificado");
    }

    @Test
    @DisplayName("GitHub: exige correo verificado y prefiere el primario verificado")
    void deberiaElegirCorreoGithubVerificado() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderClientImpl client = new OAuthProviderClientImpl(builder);

        server.expect(requestTo("http://provider.test/token"))
                .andRespond(withSuccess("{\"access_token\":\"token-github\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://provider.test/user"))
                .andExpect(header("Authorization", "token token-github"))
                .andRespond(withSuccess("{\"id\":12345,\"login\":\"octocat\",\"name\":\"Octo\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://provider.test/emails"))
                .andRespond(withSuccess("""
                        [
                          {"email":"no-verificado@example.com","primary":true,"verified":false},
                          {"email":"verificado@example.com","primary":true,"verified":true}
                        ]
                        """, MediaType.APPLICATION_JSON));

        var info = client.intercambiarYObtenInfo(
                OAuthProvider.GITHUB, github(), "code-2", "http://localhost:3000/auth/callback/github", "verifier-456");

        assertThat(info.email()).isEqualTo("verificado@example.com");
        assertThat(info.providerId()).isEqualTo("12345");
        assertThat(info.displayName()).isEqualTo("Octo");
        server.verify();
    }

    @Test
    @DisplayName("GitHub: rechaza si no hay correo verificado")
    void deberiaRechazarGithubSinCorreoVerificado() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderClientImpl client = new OAuthProviderClientImpl(builder);

        server.expect(requestTo("http://provider.test/token"))
                .andRespond(withSuccess("{\"access_token\":\"token-github\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://provider.test/user"))
                .andRespond(withSuccess("{\"id\":12345,\"login\":\"octocat\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://provider.test/emails"))
                .andRespond(withSuccess("[{\"email\":\"a@example.com\",\"primary\":true,\"verified\":false}]",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.intercambiarYObtenInfo(
                OAuthProvider.GITHUB, github(), "code-2", "http://localhost:3000/auth/callback/github", "verifier-456"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("verificado");
    }

    @Test
    @DisplayName("traduce fallos del proveedor a error de autenticación sanitizado")
    void deberiaSanitizarFalloDelProveedor() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OAuthProviderClientImpl client = new OAuthProviderClientImpl(builder);

        server.expect(requestTo("http://provider.test/token")).andRespond(withServerError());

        assertThatThrownBy(() -> client.intercambiarYObtenInfo(
                OAuthProvider.GOOGLE, google(), "code-1", "http://localhost:3000/auth/callback/google", "verifier-123"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageNotContaining("client-secret");
        server.verify();
    }
}
