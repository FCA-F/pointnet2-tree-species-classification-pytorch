package com.example.library.common;

import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import jakarta.validation.ConstraintViolationException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

@RestControllerAdvice//RestController异常处理
public class GlobalExceptionHandler {
    /**
     * 处理 @RequestBody + @Valid 校验失败的情况
     * 比如 POST /books 时，前端传了空书名，@NotBlank 校验不通过就会触发
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        // 从异常中取出绑定结果，再拿到第一个校验失败的字段信息
        FieldError fieldError = ex.getBindingResult().getFieldError();
        // 取出注解里写的 message（如"书名不能为空"），如果没有则给个兜底提示
        String message = fieldError != null ? fieldError.getDefaultMessage() : "参数校验失败";
        // 返回统一的错误格式：状态码 400 + 错误提示
        return Result.error(400, message);
    }

    /**
     * 处理表单提交 / GET 请求参数绑定校验失败的情况
     * 比如 URL 参数校验不通过
     */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBindException(BindException ex) {
        FieldError fieldError = ex.getBindingResult().getFieldError();
        String message = fieldError != null ? fieldError.getDefaultMessage() : "参数校验失败";
        return Result.error(400, message);
    }

    /**
     * 处理 @Validated 标注在类上、方法参数直接校验失败的情况
     * 比如 Controller 方法参数写了 @Min(1) Long id，传了 0 就会触发
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraintViolationException(ConstraintViolationException ex) {
        return Result.error(400, ex.getMessage());
    }

    /**
     * 处理事务异常
     */
    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusinessException(BusinessException e) {
        return Result.error(e.getCode(), e.getMessage());
    }
}
