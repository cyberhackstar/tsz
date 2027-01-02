package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.ClubBrand;
import in.sweatzone.repo.ClubBrandRepo;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Name, colour and icon of the installed app, so the club (or another club) can make it its own. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BrandController {
    private final ClubBrandRepo brands;

    public record View(String name, String shortName, String tagline, String accent, boolean customLogo, long version) {}
    public record Form(@NotBlank @Size(max = 40) String name, @NotBlank @Size(max = 12) String shortName,
                       @NotNull @Size(max = 40) String tagline,
                       @NotNull @Pattern(regexp = "#[0-9a-fA-F]{6}") String accent) {}

    private ClubBrand current() {
        return brands.findById(1L).orElseGet(ClubBrand::new);
    }

    private static View view(ClubBrand b) {
        return new View(b.getName(), b.getShortName(), b.getTagline(), b.getAccent(), b.getLogo() != null, b.getVersion());
    }

    @GetMapping("/public/brand")
    public View brand() {
        return view(current());
    }

    @GetMapping(value = "/public/manifest.webmanifest", produces = "application/manifest+json")
    public Map<String, Object> manifest() {
        var b = current();
        var icons = new ArrayList<Map<String, String>>();
        for (int size : new int[] {192, 512}) {
            var src = b.getLogo() == null ? "/club-" + size + ".png" : "/api/public/brand/icon/" + size + "?v=" + b.getVersion();
            icons.add(Map.of("src", src, "sizes", size + "x" + size, "type", "image/png", "purpose", "any"));
        }
        return Map.of("id", "/", "name", b.getName(), "short_name", b.getShortName(), "start_url", "/app/home",
            "display", "standalone", "scope", "/", "background_color", "#0e0e0d", "theme_color", "#0e0e0d",
            "icons", icons);
    }

    @GetMapping("/public/brand/icon/{size}")
    public ResponseEntity<byte[]> icon(@PathVariable int size) {
        var logo = current().getLogo();
        if (logo == null || (size != 192 && size != 512)) throw Access.notFound();
        var image = Images.read(logo, "png", 2048);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(Images.write(image, "png", size, size));
    }

    @PutMapping("/brand")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public View change(@Valid @RequestBody Form form) {
        if (contrastOnDark(form.accent()) < 4.5) throw bad("Choose a lighter accent colour so text stays readable");
        var b = current();
        b.setName(form.name().trim());
        b.setShortName(form.shortName().trim());
        b.setTagline(form.tagline().trim());
        b.setAccent(form.accent().toLowerCase(Locale.ROOT));
        b.setVersion(b.getVersion() + 1);
        return view(brands.save(b));
    }

    @PostMapping(value = "/brand/logo", consumes = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public View logo(@RequestBody byte[] body) {
        if (body.length > 900_000) throw bad("Use a PNG under 900 KB");
        var image = Images.read(body, "png", 2048);
        if (image.getWidth() != image.getHeight() || image.getWidth() < 512) throw bad("Use a square PNG of at least 512 pixels");
        var b = current();
        b.setLogo(Images.write(image, "png", 512, 512));
        b.setVersion(b.getVersion() + 1);
        return view(brands.save(b));
    }

    @DeleteMapping("/brand/logo")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public View removeLogo() {
        var b = current();
        b.setLogo(null);
        b.setVersion(b.getVersion() + 1);
        return view(brands.save(b));
    }

    /** WCAG contrast ratio against the app's near-black background. */
    static double contrastOnDark(String hex) {
        double[] weight = {0.2126, 0.7152, 0.0722};
        double light = 0;
        for (int i = 0; i < 3; i++) {
            double c = Integer.parseInt(hex.substring(1 + i * 2, 3 + i * 2), 16) / 255.0;
            light += weight[i] * (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
        }
        return (light + 0.05) / (0.0044 + 0.05);
    }
}
