package com.smartfootball.common.security;

import com.smartfootball.common.tenant.TenantContext;
import com.smartfootball.common.tenant.TenantOperations;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.UUID;

public class TenantAuthenticationFilter extends OncePerRequestFilter {
    private final TenantOperations tenants;
    private final boolean requireStaffMfa;
    public TenantAuthenticationFilter(TenantOperations tenants, boolean requireStaffMfa) { this.tenants = tenants; this.requireStaffMfa = requireStaffMfa; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) { chain.doFilter(request, response); return; }
        if (request.getRequestURI().equals("/api/v1/auth/me") || request.getRequestURI().equals("/api/v1/auth/config")) {
            chain.doFilter(request, response); return;
        }
        UUID academy;
        boolean invitationScope;
        try {
            String claim = jwt.getClaimAsString("academy_id");
            invitationScope = claim == null && request.getRequestURI().matches("/api/v1/invitations/[0-9a-fA-F-]{36}/[A-Za-z0-9_-]{43}/accept");
            if (invitationScope)
                claim = request.getRequestURI().split("/")[4];
            academy = UUID.fromString(claim);
            if (TenantContext.SYSTEM.equals(academy)) throw new IllegalArgumentException();
        }
        catch (RuntimeException e) { deny(response, "A valid academy_id claim is required."); return; }
        boolean staff = AuthenticationClaims.isStaff(authentication);
        boolean mfa = AuthenticationClaims.hasMfa(jwt);
        if (requireStaffMfa && staff && !mfa) { deny(response, "Staff accounts require multi-factor authentication."); return; }
        try {
            TenantContext.withTenant(academy, () -> {
                if (!invitationScope) tenants.register(academy);
                try { chain.doFilter(request, response); }
                catch (IOException | ServletException e) { throw new FilterFailure(e); }
                return null;
            });
        } catch (FilterFailure e) {
            if (e.getCause() instanceof IOException io) throw io;
            throw (ServletException)e.getCause();
        }
    }
    private void deny(HttpServletResponse response, String message) throws IOException {
        response.setStatus(403); response.setContentType("application/problem+json");
        response.getWriter().write("{\"status\":403,\"title\":\"Forbidden\",\"detail\":\"" + message + "\"}");
    }
    private static class FilterFailure extends RuntimeException { FilterFailure(Exception cause) { super(cause); } }
}
