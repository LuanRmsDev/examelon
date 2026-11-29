# Auth emails

Branded templates for Supabase Auth. Push all six (templates and subjects) with one command:

```sh
SUPABASE_ACCESS_TOKEN=sbp_... deploy/auth-emails/push.sh <project-ref>   # add --dry-run to only check the files
```

The token is a personal access token (Supabase → Account → Access Tokens); nothing is stored. Or paste each file by hand:
**Authentication → Emails → Templates**, pick the template, set the subject and paste the HTML into the message body.

| Supabase template | File | Subject |
| --- | --- | --- |
| Confirm sign up | `confirm-signup.html` | Confirm your email |
| Reset password | `recovery.html` | Reset your password |
| Magic link | `magic-link.html` | Your sign-in link |
| Change email address | `email-change.html` | Confirm your new email |
| Invite user | `invite.html` | You're invited to Examelon |
| Reauthentication | `reauthentication.html` | Your confirmation code |

Rules for editing them:

- Table layout and inline styles only: mail clients ignore most modern CSS. Fonts fall back to Helvetica or Arial because the brand fonts do not load in mail clients.
- Colors are the light-theme tokens in `design-system/tokens.json`. The templates force a light color scheme on purpose; a dark inversion by the client can wash out the logo.
- The logo is a PNG served by the web app (`https://examelon.app/email/logo.png`, from `composeApp/src/wasmJsMain/resources/email/`). Gmail and Outlook do not show SVG. Do not rename it: old emails keep pointing at it.
- Copy follows the design system voice: sentence case, no emoji, no exclamation marks.
- Only `{{ .ConfirmationURL }}`, `{{ .Token }}`, `{{ .Email }}` and `{{ .NewEmail }}` are used. Do not use `{{ .SiteURL }}` for links; the redirect is set by the app.
