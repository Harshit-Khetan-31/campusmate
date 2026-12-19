package com.campusmate.importer;

import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.importer.ImportService.ImportResult;
import com.campusmate.importer.ImportService.NamedFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/import")
public class ImportController {

    private static final int MAX_FILES = 10;
    private final ImportService imports;
    private final PhotoReader photos;

    public ImportController(ImportService imports, PhotoReader photos) {
        this.imports = imports;
        this.photos = photos;
    }

    /** Reads a photo into draft rows. Nothing is saved: the student checks the rows, then they go through /import/auto. */
    @PostMapping("/photo")
    public ApiResponse<PhotoReader.PhotoRead> photo(@RequestParam("image") MultipartFile image,
                                                    @RequestParam(value = "type", required = false) String type) {
        CurrentUser.id();
        return ApiResponse.ok(photos.read(bytes(image), type));
    }

    @GetMapping("/templates/{type}")
    public ResponseEntity<byte[]> template(@PathVariable String type) {
        ImportType t = ImportType.fromSlug(type)
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "No template called " + type + "."));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + t.slug() + "-template.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(t.template().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/preview")
    public ApiResponse<ImportResult> preview(@RequestParam("file") MultipartFile file, @RequestParam("type") String type) {
        return ApiResponse.ok(imports.preview(CurrentUser.id(), file.getOriginalFilename(), bytes(file), type));
    }

    @PostMapping("/commit")
    public ApiResponse<ImportResult> commit(@RequestParam("file") MultipartFile file, @RequestParam("type") String type,
                                            @RequestParam(value = "mode", defaultValue = "replace") String mode) {
        return ApiResponse.ok(imports.commit(CurrentUser.id(), file.getOriginalFilename(), bytes(file), type, "replace".equalsIgnoreCase(mode)));
    }

    @PostMapping("/auto")
    public ApiResponse<List<ImportResult>> auto(@RequestParam("files") List<MultipartFile> files,
                                                @RequestParam(value = "mode", defaultValue = "preview") String mode,
                                                @RequestParam(value = "replace", defaultValue = "true") boolean replace) {
        if (files.isEmpty() || files.size() > MAX_FILES) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Drop between 1 and " + MAX_FILES + " files.");
        }
        List<NamedFile> named = new ArrayList<>();
        files.forEach(f -> named.add(new NamedFile(f.getOriginalFilename(), bytes(f))));
        return ApiResponse.ok(imports.auto(CurrentUser.id(), named, "commit".equalsIgnoreCase(mode), replace));
    }

    private static byte[] bytes(MultipartFile f) {
        try {
            return f.getBytes();
        } catch (IOException e) {
            throw new CampusMateException(ErrorCode.IMPORT_INVALID, "Could not read the uploaded file.");
        }
    }
}
