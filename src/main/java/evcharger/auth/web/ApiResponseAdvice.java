package evcharger.auth.web;

import evcharger.auth.web.dto.OrgDto.PageResponse;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.beans.Introspector;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice(basePackages = "evcharger.auth.web")
public class ApiResponseAdvice implements ResponseBodyAdvice<Object> {
    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return returnType.getContainingClass() != JwksController.class;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
                                  Class<? extends HttpMessageConverter<?>> converterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        int code = ((ServletServerHttpResponse) response).getServletResponse().getStatus();
        if (code == HttpStatus.NO_CONTENT.value()) {
            return null;
        }
        Object payload = body;
        if (body instanceof PageResponse<?> page) {
            Map<String, Object> list = new LinkedHashMap<>();
            list.put(resourceName(returnType), page.content());
            list.put("totalCount", page.totalElements());
            payload = list;
        } else if (body instanceof List<?> items) {
            payload = Map.of(resourceName(returnType), items, "totalCount", items.size());
        }
        return ApiResponse.success(payload, HttpStatus.valueOf(code));
    }

    private static String resourceName(MethodParameter returnType) {
        Class<?> itemType = ResolvableType.forMethodParameter(returnType).getGeneric(0).resolve();
        if (itemType == null || !itemType.getSimpleName().endsWith("Response")) {
            throw new IllegalStateException("Cannot determine list resource for " + returnType);
        }
        String name = itemType.getSimpleName();
        return Introspector.decapitalize(name.substring(0, name.length() - "Response".length()));
    }
}
