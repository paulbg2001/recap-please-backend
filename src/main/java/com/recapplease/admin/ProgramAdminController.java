package com.recapplease.admin;

import com.recapplease.lineup.ProgramImporter;
import com.recapplease.lineup.Setlists;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin")
class ProgramAdminController {

    private final ProgramImporter importer;
    private final Setlists setlists;

    ProgramAdminController(ProgramImporter importer, Setlists setlists) {
        this.importer = importer;
        this.setlists = setlists;
    }

    /** setlists.csv: artist,stage,startsAt,title,minutes. Replaces every setlist. */
    @PostMapping(value = "/setlists", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Setlists.Imported replaceSetlists(@RequestPart("setlists") MultipartFile file) throws IOException {
        return setlists.replace(file.getBytes());
    }

    @PostMapping(value = "/program", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ProgramImporter.Imported replace(@RequestPart("stages") MultipartFile stages,
            @RequestPart("slots") MultipartFile slots) throws IOException {
        return importer.replace(stages.getBytes(), slots.getBytes());
    }
}
