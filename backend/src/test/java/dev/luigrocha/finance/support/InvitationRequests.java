package dev.luigrocha.finance.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The invitee's endpoints: the token goes in the POST body, never in the URL (security review 2, N6). */
public final class InvitationRequests {

    private InvitationRequests() {
    }

    public static MockHttpServletRequestBuilder previewRequest(String token) {
        return withToken("/api/v1/invitations/preview", token);
    }

    public static MockHttpServletRequestBuilder acceptRequest(String token) {
        return withToken("/api/v1/invitations/accept", token);
    }

    public static MockHttpServletRequestBuilder pendingInvitationRequest(String token) {
        return withToken("/api/v1/auth/pending-invitation", token);
    }

    private static MockHttpServletRequestBuilder withToken(String url, String token) {
        return post(url).contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + token + "\"}");
    }
}
