package app.http.controllers;

import java.util.Map;

import org.springframework.stereotype.Component;

import app.http.requests.LoginRequest;
import app.models.User;
import net.dobeen.jaravel.api.openapi.ApiDoc;
import net.dobeen.jaravel.api.openapi.ApiResponse;
import net.dobeen.jaravel.auth.Auth;
import net.dobeen.jaravel.auth.Authenticatable;
import net.dobeen.jaravel.auth.UserProvider;
import net.dobeen.jaravel.auth.guard.JwtGuard;
import net.dobeen.jaravel.auth.guard.TokenGuard;
import net.dobeen.jaravel.http.HttpException;
import net.dobeen.jaravel.http.Response;

/**
 * 凭据换令牌。示例刻意不建会话：API 不需要 cookie。
 */
@Component
public class AuthController {

    @ApiDoc(summary = "用邮箱密码换 API token",
            description = "返回的明文 token 只出现这一次；服务端只存 SHA-256。",
            tags = "Auth",
            responses = {
                    @ApiResponse(code = 200, description = "签发成功"),
                    @ApiResponse(code = 422, description = "凭据不正确")
            })
    public Response token(LoginRequest form) {
        Authenticatable principal = authenticate(form);
        var guard = (TokenGuard) Auth.guard("api");
        var token = guard.issue(principal, "api");
        return Response.json(Map.of(
                "token", token.plainText(),
                "token_type", "Bearer",
                "expires_at", token.expiresAt() == null ? "" : token.expiresAt().toString()));
    }

    @ApiDoc(summary = "用邮箱密码换 JWT",
            description = "JWT 是无状态的；示例里 ttl 为 1 小时。",
            tags = "Auth",
            responses = {
                    @ApiResponse(code = 200, description = "签发成功"),
                    @ApiResponse(code = 422, description = "凭据不正确")
            })
    public Response jwt(LoginRequest form) {
        Authenticatable principal = authenticate(form);
        var guard = (JwtGuard) Auth.guard("jwt");
        return Response.json(Map.of(
                "token", guard.issue(principal),
                "token_type", "Bearer"));
    }

    @ApiDoc(summary = "当前 token 对应的用户", tags = "Auth")
    public Object me() {
        User user = Auth.userOrFail(User.class);
        return Map.of("id", user.id, "name", user.name, "email", user.email, "guard", "token");
    }

    @ApiDoc(summary = "当前 JWT 对应的用户", tags = "Auth")
    public Object meJwt() {
        User user = Auth.userOrFail(User.class);
        return Map.of("id", user.id, "name", user.name, "email", user.email, "guard", "jwt");
    }

    /**
     * 用 provider 校验凭据，**不写会话**。
     *
     * <p>这比 {@code Auth.attempt(...)} 更适合 API:后者需要一个会话,
     * 而这里的目标只是确认「这个人和密码对不对」,然后签发令牌。
     */
    private Authenticatable authenticate(LoginRequest form) {
        UserProvider provider = Auth.guard("api").provider();
        var credentials = form.credentials();
        return provider.retrieveByCredentials(credentials)
                .filter(user -> provider.validateCredentials(user, credentials))
                .orElseThrow(() -> new HttpException(422, "邮箱或密码不正确"));
    }
}
