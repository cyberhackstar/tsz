package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import java.time.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * Progress photographs belong to the member. Their current coach sees them only while sharing is on.
 * The owner has no view of them in the app.
 */
@RestController
@RequestMapping("/api/members/{id}/photos")
@RequiredArgsConstructor
public class PhotoController {
    private static final int LIMIT = 60;
    private final ProgressPhotoRepo photos;
    private final UserRepo users;
    private final Access access;
    private final Clock clock;

    public record Gallery(boolean shared, List<ProgressPhotoRepo.Meta> photos) {}
    public record Sharing(boolean shared) {}

    @GetMapping
    @Transactional(readOnly = true)
    public Gallery list(@PathVariable long id) {
        var me = access.me();
        var member = access.member(id);
        if (me.getRole() == Role.TRAINER && !member.isSharePhotos()) return new Gallery(false, List.of());
        viewable(id);
        return new Gallery(member.isSharePhotos(), photos.meta(id));
    }

    @GetMapping("/{photo}")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> image(@PathVariable long id, @PathVariable long photo) {
        viewable(id);
        var found = photos.findByIdAndMemberId(photo, id).orElseThrow(Access::notFound);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
            .body(found.getImage());
    }

    @PostMapping(consumes = MediaType.IMAGE_JPEG_VALUE)
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void add(@PathVariable long id, @RequestParam String pose, @RequestBody byte[] body) {
        own(id);
        if (!List.of("FRONT", "SIDE", "BACK").contains(pose)) throw bad("Choose front, side or back");
        if (body.length > 900_000) throw bad("The photo is too large");
        if (photos.countByMemberId(id) >= LIMIT) throw bad("Delete an older photo first");
        var image = Images.read(body, "jpeg", 2000);
        var photo = new ProgressPhoto();
        photo.setMemberId(id);
        photo.setTakenOn(LocalDate.now(clock));
        photo.setPose(pose);
        photo.setImage(Images.write(image, "jpg", image.getWidth(), image.getHeight()));
        photos.save(photo);
    }

    @DeleteMapping("/{photo}")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void remove(@PathVariable long id, @PathVariable long photo) {
        own(id);
        photos.delete(photos.findByIdAndMemberId(photo, id).orElseThrow(Access::notFound));
    }

    @PutMapping("/sharing")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void share(@PathVariable long id, @RequestBody Sharing body) {
        own(id).setSharePhotos(body.shared());
    }

    private User own(long id) {
        if (id != access.currentId()) throw Access.notFound();
        return users.lockById(id).orElseThrow(Access::notFound);
    }

    private User viewable(long id) {
        var me = access.me();
        var member = access.member(id);
        if (me.getRole() == Role.ADMIN || (me.getRole() == Role.TRAINER && !member.isSharePhotos())) {
            throw Access.notFound();
        }
        return member;
    }
}
