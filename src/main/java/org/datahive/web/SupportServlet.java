package org.datahive.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.datahive.dao.SupportDao;
import org.datahive.model.User;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/** Public help center and contact form. Requests are stored for the administrator support queue. */
@WebServlet(name = "SupportServlet", urlPatterns = {"/contact", "/help"})
public final class SupportServlet extends HttpServlet {
    private static final Pattern EMAIL = Pattern.compile("(?i)^[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$");
    private static final String[] CATEGORIES = {"ACCOUNT", "DATASETS", "EXPERIMENTS", "BILLING", "OTHER"};
    private final SupportDao supportDao = new SupportDao();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        HttpSession session = request.getSession(true);
        String token = (String) session.getAttribute(AuthFilter.CSRF_SESSION_KEY);
        if (token == null) {
            token = UUID.randomUUID().toString();
            session.setAttribute(AuthFilter.CSRF_SESSION_KEY, token);
        }
        request.setAttribute("csrfToken", token);
        User user = session.getAttribute(AuthFilter.USER_SESSION_KEY) instanceof User active && active.isActive()
                ? active : null;
        request.setAttribute("signedIn", user != null);
        if (user != null) {
            request.setAttribute("currentUser", user);
            request.setAttribute("isAdmin", user.getRole() == org.datahive.model.Role.ADMIN);
            request.setAttribute("name", user.getFullName());
            request.setAttribute("email", user.getEmail());
        }
        request.setAttribute("currentPage", request.getServletPath().substring(1));
        String view = "/WEB-INF/views/" + ("/help".equals(request.getServletPath()) ? "help.jsp" : "contact.jsp");
        request.getRequestDispatcher(view).forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String path = request.getServletPath();
        String view = "/WEB-INF/views/" + ("/help".equals(path) ? "help.jsp" : "contact.jsp");
        HttpSession session = request.getSession(false);
        String expected = session == null ? null : (String) session.getAttribute(AuthFilter.CSRF_SESSION_KEY);
        if (expected == null || !expected.equals(request.getParameter("csrfToken"))) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "This form expired. Reload and try again.");
            return;
        }
        // Quietly accept bot submissions without storing them.
        if (clean(request.getParameter("website")).isEmpty()) {
            String name = clean(request.getParameter("name"));
            String email = clean(request.getParameter("email")).toLowerCase(Locale.ROOT);
            String category = clean(request.getParameter("category"));
            String subject = clean(request.getParameter("subject"));
            String message = clean(request.getParameter("message"));
            String error = validate(name, email, category, subject, message);
            if (error != null) {
                request.setAttribute("formError", error);
                request.setAttribute("name", name);
                request.setAttribute("email", email);
                request.setAttribute("category", category);
                request.setAttribute("subject", subject);
                request.setAttribute("message", message);
                request.setAttribute("csrfToken", expected);
                request.setAttribute("signedIn", session.getAttribute(AuthFilter.USER_SESSION_KEY) != null);
                Object sessionUser = session.getAttribute(AuthFilter.USER_SESSION_KEY);
                if (sessionUser instanceof User active && active.isActive()) {
                    request.setAttribute("currentUser", active);
                    request.setAttribute("isAdmin", active.getRole() == org.datahive.model.Role.ADMIN);
                    if (name.isEmpty()) request.setAttribute("name", active.getFullName());
                    if (email.isEmpty()) request.setAttribute("email", active.getEmail());
                }
                request.setAttribute("currentPage", path.substring(1));
                request.getRequestDispatcher(view).forward(request, response);
                return;
            }
            String reference = "DH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            try {
                supportDao.create(reference, name, email, category, subject, message);
            } catch (SQLException exception) {
                throw new ServletException("Could not save the support request", exception);
            }
            response.sendRedirect(request.getContextPath() + path + "?sent=" + reference);
            return;
        }
        response.sendRedirect(request.getContextPath() + path + "?sent=received");
    }

    private static String validate(String name, String email, String category, String subject, String message) {
        if (name.length() < 2 || name.length() > 120) return "Enter your name (2-120 characters).";
        if (email.length() > 190 || !EMAIL.matcher(email).matches()) return "Enter a valid email address.";
        boolean knownCategory = false;
        for (String item : CATEGORIES) knownCategory |= item.equals(category);
        if (!knownCategory) return "Choose a support topic.";
        if (subject.length() < 4 || subject.length() > 180) return "Enter a subject (4-180 characters).";
        if (message.length() < 12 || message.length() > 4000) return "Describe the issue in 12-4,000 characters.";
        return null;
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
