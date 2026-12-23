package online.graphica.gantt.web;

import online.graphica.gantt.core.CycleException;
import online.graphica.gantt.core.PlannerException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Превращает ошибки ядра в ответы сервера с понятным текстом. */
@RestControllerAdvice
class ApiErrors {
    record Error(String message) {
    }

    @ExceptionHandler(ProjectNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Error notFound(PlannerException e) {
        return new Error(e.getMessage());
    }

    @ExceptionHandler(CycleException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    Error cycle(PlannerException e) {
        return new Error(e.getMessage());
    }

    @ExceptionHandler(PlannerException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Error refused(PlannerException e) {
        return new Error(e.getMessage());
    }
}
