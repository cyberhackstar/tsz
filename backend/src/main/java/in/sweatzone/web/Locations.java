package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.Branch;
import in.sweatzone.repo.BranchRepo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/branches")
@RequiredArgsConstructor
public class Locations {
    private final BranchRepo branches;

    public long check(Long id) {
        if (id == null) return 1L;
        if (!branches.existsById(id)) throw bad("Choose a listed branch");
        return id;
    }

    @GetMapping
    public List<Branch> list() {
        return branches.findAllByOrderByIdAsc();
    }

    public record Location(@NotBlank @Size(max=80) String name, @NotBlank @Size(max=200) String address,
                           @NotNull @Pattern(regexp="[6-9][0-9]{9}") String phone) {}

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Branch open(@Valid @RequestBody Location form) {
        if (branches.existsByNameIgnoreCase(form.name().trim())) throw bad("Branch already exists");
        var b = new Branch();
        b.setName(form.name().trim());
        b.setAddress(form.address().trim());
        b.setPhone(form.phone());
        return branches.save(b);
    }
}
