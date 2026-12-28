package com.basewebapp.web.rest.errors;

import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/exception-translator-test")
public class ExceptionTranslatorTestController {

    private final UserRepository userRepository;

    private final AuthorityRepository authorityRepository;

    private final EntityManager entityManager;

    public ExceptionTranslatorTestController(
        UserRepository userRepository,
        AuthorityRepository authorityRepository,
        EntityManager entityManager
    ) {
        this.userRepository = userRepository;
        this.authorityRepository = authorityRepository;
        this.entityManager = entityManager;
    }

    /** Come la cancellazione di un'entità generata, che non controlla prima se altri la riferiscono. */
    @DeleteMapping("/authorities/{name}")
    public void deleteAuthority(@PathVariable("name") String name) {
        authorityRepository.deleteById(name);
    }

    @GetMapping("/concurrency-failure")
    public void concurrencyFailure() {
        throw new ConcurrencyFailureException("test concurrency failure");
    }

    @PostMapping("/method-argument")
    public void methodArgument(@Valid @RequestBody TestDTO testDTO) {
        // empty method
    }

    @GetMapping("/missing-servlet-request-part")
    public void missingServletRequestPartException(@RequestPart("part") String part) {
        // empty method
    }

    @GetMapping("/missing-servlet-request-parameter")
    public void missingServletRequestParameterException(@RequestParam("param") String param) {
        // empty method
    }

    @GetMapping("/access-denied")
    public void accessdenied() {
        throw new AccessDeniedException("test access denied!");
    }

    @GetMapping("/unauthorized")
    public void unauthorized() {
        throw new BadCredentialsException("test authentication failed!");
    }

    @GetMapping("/bad-request-alert")
    public void badRequestAlert() {
        throw new BadRequestAlertException("test bad request", "entity", "testkey");
    }

    @GetMapping("/binding-failure")
    public void bindingFailure(@Valid @ModelAttribute TestBinding binding) {
        // The binding fails before the method is called.
    }

    @GetMapping("/response-status")
    public void exceptionWithResponseStatus() {
        throw new TestResponseStatusException();
    }

    /** Come l'elenco di un'entità generata senza relazioni. */
    @GetMapping("/sort")
    public void sort(Pageable pageable) {
        userRepository.findAll(pageable);
    }

    /** Come l'elenco di un'entità generata con relazioni: l'ordinamento finisce in una query già scritta. */
    @GetMapping("/sort-with-relationship")
    public void sortWithRelationship(Pageable pageable) {
        String property = pageable.getSort().iterator().next().getProperty();
        entityManager.createQuery("select u from User u left join fetch u.authorities order by u." + property).getResultList();
    }

    @GetMapping("/internal-server-error")
    public void internalServerError() {
        throw new RuntimeException();
    }

    public static class TestBinding {

        private Integer number;

        public Integer getNumber() {
            return number;
        }

        public void setNumber(Integer number) {
            this.number = number;
        }
    }

    public static class TestDTO {

        @NotNull
        private String test;

        public String getTest() {
            return test;
        }

        public void setTest(String test) {
            this.test = test;
        }
    }

    @ResponseStatus(value = HttpStatus.BAD_REQUEST, reason = "test response status")
    @SuppressWarnings("serial")
    public static class TestResponseStatusException extends RuntimeException {}
}
