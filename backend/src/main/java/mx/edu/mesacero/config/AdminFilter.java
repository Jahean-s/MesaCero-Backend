package mx.edu.mesacero.config;
import jakarta.servlet.*;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.security.TokenService;
@WebFilter(urlPatterns="/api/admin/*")
public class AdminFilter implements Filter {
    private static final Set<String> STAFF=Set.of("administrador","mesero","cajero");
    public static boolean allowed(String role,String method,String resource,String vista){
        if("administrador".equals(role))return true;
        if("mesero".equals(role)){
            if("GET".equals(method))return Set.of("mesas","productos","categorias","zonas","pedidos","pedido-detalles").contains(resource)
                ||("reportes".equals(resource)&&Set.of("vw_cuenta_pedidos","vw_pedidos_detalle").contains(vista==null?"":vista));
            return ("POST".equals(method)&&"comandas".equals(resource))||("PUT".equals(method)&&"pedidos".equals(resource));
        }
        if("cajero".equals(role)){
            if("GET".equals(method))return Set.of("pagos","turnos-caja","pedidos").contains(resource)
                ||("reportes".equals(resource)&&Set.of("vw_cuenta_pedidos","vw_pedidos_detalle","vw_cortes_caja").contains(vista==null?"":vista));
            return ("POST".equals(method)&&Set.of("pagos","turnos-caja").contains(resource))||("PUT".equals(method)&&"turnos-caja".equals(resource));
        }
        return false;
    }
    @Override public void doFilter(ServletRequest req,ServletResponse res,FilterChain chain)throws IOException,ServletException{
        var r=(HttpServletRequest)req;var s=(HttpServletResponse)res;
        if("OPTIONS".equals(r.getMethod())){chain.doFilter(req,res);return;}
        String header=r.getHeader("Authorization");
        var claims=header!=null&&header.startsWith("Bearer ")?TokenService.verify(header.substring(7).trim()):null;
        if(claims==null){Api.error(s,401,"Inicia sesión");return;}
        String resource=r.getRequestURI().substring((r.getContextPath()+"/api/admin/").length()).split("/")[0];
        if(!STAFF.contains(claims.rol())||!allowed(claims.rol(),r.getMethod(),resource,r.getParameter("vista"))){Api.error(s,403,"No tienes permiso");return;}
        r.setAttribute("auth.userId",claims.userId());r.setAttribute("auth.rol",claims.rol());chain.doFilter(req,res);
    }
}