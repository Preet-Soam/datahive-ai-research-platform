package org.datahive.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.datahive.model.User;

import java.io.IOException;

/** Public overview of the work contributed by the DataHive project team. */
@WebServlet(name = "ContributionsServlet", urlPatterns = "/contributions")
public final class ContributionsServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        User user = session != null && session.getAttribute(AuthFilter.USER_SESSION_KEY) instanceof User active
                && active.isActive() ? active : null;

        request.setAttribute("currentPage", "contributions");
        request.setAttribute("signedIn", user != null);
        if (user != null) {
            request.setAttribute("currentUser", user);
            request.setAttribute("isAdmin", user.getRole() == org.datahive.model.Role.ADMIN);
        }
        request.getRequestDispatcher("/WEB-INF/views/contributions.jsp").forward(request, response);
    }
}
