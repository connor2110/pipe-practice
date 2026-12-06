package io.github.connor2110.pipepractice.api.plan;

import io.github.connor2110.pipepractice.api.plan.PlanService.OrderRequest;
import io.github.connor2110.pipepractice.api.plan.PlanService.SessionPlanRequest;
import io.github.connor2110.pipepractice.api.plan.PlanService.SessionPlanResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Session plans: the piper's ordered blocks, which rotate A, B, C, A... A new plan goes at the end
 * of the rotation; {@code PUT /session-plans/order} reorders them. The work is PlanService's, which
 * the assistant uses too, so both are checked alike.
 */
@RestController
@RequestMapping("/session-plans")
class SessionPlanController {

    private final PlanService plans;

    SessionPlanController(PlanService plans) {
        this.plans = plans;
    }

    /** The plans in rotation order. */
    @GetMapping
    List<SessionPlanResponse> list() {
        return plans.list();
    }

    @GetMapping("/{id}")
    SessionPlanResponse get(@PathVariable long id) {
        return plans.get(id);
    }

    @PostMapping
    ResponseEntity<SessionPlanResponse> add(@Valid @RequestBody SessionPlanRequest request) {
        SessionPlanResponse added = plans.add(request);
        return ResponseEntity.created(URI.create("/session-plans/" + added.id())).body(added);
    }

    @PutMapping("/{id}")
    SessionPlanResponse change(@PathVariable long id, @Valid @RequestBody SessionPlanRequest request) {
        return plans.change(id, request);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable long id) {
        plans.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** Reorders the rotation: the list must hold every plan's id, once. */
    @PutMapping("/order")
    List<SessionPlanResponse> reorder(@Valid @RequestBody OrderRequest request) {
        return plans.reorder(request);
    }
}
