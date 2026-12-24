package com.answerscripts.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

@RestController
public class LoginPageController {

    @GetMapping(value = "/login", produces = "text/html")
    String loginPage(
            HttpServletRequest request,
            @RequestParam(required = false) String error,
            @RequestParam(required = false) String logout) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        String csrfField = token == null ? "" : "<input type=\"hidden\" name=\""
                + HtmlUtils.htmlEscape(token.getParameterName()) + "\" value=\""
                + HtmlUtils.htmlEscape(token.getToken()) + "\">";
        String notice = error != null ? "<p role=\"alert\">Username, email, or password is incorrect.</p>"
                : logout != null ? "<p role=\"status\">You have signed out.</p>" : "";
        return """
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <title>Sign in · ScriptDesk</title>
                  <style>
                    body { font: 16px system-ui, sans-serif; margin: 0; min-height: 100vh;
                           display: grid; place-items: center; background: #f4f7fb; color: #17243a; }
                    main { width: min(24rem, calc(100%% - 2rem)); padding: 2rem; border: 1px solid #d9e2ef;
                           border-radius: 1rem; background: white; box-shadow: 0 1rem 2rem #17243a12; }
                    h1 { margin-top: 0; } label { display: block; margin: 1rem 0 .35rem; font-weight: 600; }
                    input { box-sizing: border-box; width: 100%%; padding: .75rem; border: 1px solid #b8c6d8;
                            border-radius: .5rem; font: inherit; }
                    button { margin-top: 1.25rem; width: 100%%; padding: .8rem; border: 0;
                             border-radius: .5rem; background: #1f67b5; color: white; font: inherit; font-weight: 600; }
                    [role=alert] { color: #a12622; }
                  </style>
                </head>
                <body><main><h1>Sign in</h1><p>Use your username or email address.</p>
                  %s
                  <form method="post" action="/login">
                    %s
                    <label for="username">Username or email</label>
                    <input id="username" name="username" type="text" autocomplete="username" required autofocus>
                    <label for="password">Password</label>
                    <input id="password" name="password" type="password" autocomplete="current-password" required>
                    <button type="submit">Sign in</button>
                  </form>
                </main></body></html>
                """.formatted(notice, csrfField);
    }
}
