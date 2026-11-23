package com.example.library.interceptor;
import com.example.library.annotation.RequireRole;
import com.example.library.common.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class JwtAuthInterceptor implements HandlerInterceptor{//拦截器
    private final JwtUtil jwtUtil;

    public JwtAuthInterceptor(JwtUtil jwtUtil){
        this.jwtUtil=jwtUtil;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,//前端请求，Servlet程序
            HttpServletResponse response,
            Object handler//最终去哪里
    )throws Exception{
        if("OPTIONS".equalsIgnoreCase(request.getMethod())){//如果是'options'请求，直接通过
            return true;
        }

        String authorization=request.getHeader("Authorization");//从请求头获取通行证
        if(authorization==null||!authorization.startsWith("Bearer ")){
            writeUnauthorized(response,"请先登录");
            return false;
        }

        String token=authorization.substring(7);

        if(!jwtUtil.isValid(token)){
            writeUnauthorized(response, "登录已失效，请重新登录");
            return false;
        }
        //身份处理
        if(handler instanceof HandlerMethod handlerMethod){
            RequireRole requireRole=handlerMethod.getMethodAnnotation(RequireRole.class);
            if(requireRole!=null){
                String currentRole=jwtUtil.getRole(token);
                if(!requireRole.value().equals(currentRole)){
                    writeForbidden(response,"没有权限执行此操作");
                    return false;
                }
            }
        }
        return true;
    }

    private void writeUnauthorized(HttpServletResponse response,String message)
    throws Exception{
        response.setStatus(401);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":401,\"message\":\""+message+"\",\"data\":null}");
    }

    private void writeForbidden(
            HttpServletResponse response,
            String message
    )throws Exception{
        response.setStatus(403);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"code\":403,\"message\":\""
                        + message
                        + "\",\"data\":null}"
        );
    }


}
