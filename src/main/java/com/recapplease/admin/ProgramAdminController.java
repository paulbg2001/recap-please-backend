package com.recapplease.admin;

import com.recapplease.lineup.ProgramImporter;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/program")
class ProgramAdminController {

    private final ProgramImporter importer;

    ProgramAdminController(ProgramImporter importer) {
        this.importer = importer;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ProgramImporter.Imported replace(@RequestPart("stages") MultipartFile stages,
            @RequestPart("slots") MultipartFile slots) throws IOException {
        return importer.replace(stages.getBytes(), slots.getBytes());
    }
}
