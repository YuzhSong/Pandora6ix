package com.pandora6ix.backend.crm;

import com.pandora6ix.backend.service.IdentityService;
import com.pandora6ix.backend.api.Contracts;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
class CrmContractController {
    private final IdentityService identities;
    private final CrmContracts contracts;

    CrmContractController(IdentityService identities, CrmContracts contracts) {
        this.identities = identities;
        this.contracts = contracts;
    }

    @GetMapping("/crm/contracts")
    public List<Map<String,Object>> list(@RequestParam(required = false) String q,
            @RequestParam(required = false) CrmContracts.Expiry expiry, @RequestParam(defaultValue = "0") int offset,
            @RequestParam(required = false) String departmentId, @RequestParam(required = false) String orgUnitId,
            @RequestParam(required = false) String employeeUserId, @RequestParam(required = false) Boolean hasAttachment) {
        return contracts.list(identities.current(), q, expiry, offset, departmentId, orgUnitId, employeeUserId, hasAttachment);
    }

    @GetMapping("/crm/contracts/{id}")
    public Map<String,Object> get(@PathVariable String id) {
        return contracts.get(identities.current(), id);
    }

    @PostMapping(value = "/crm/contracts/extract-word", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String,Object> extractWord(@RequestPart("file") MultipartFile file) {
        identities.current().admin();
        return Map.of("text", ContractDocuments.wordText(ContractDocuments.read(file)));
    }

    @PostMapping("/crm/contracts")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> create(@Valid @RequestBody Contracts.EmploymentContract input) {
        identities.current().admin();
        throw com.pandora6ix.backend.api.BusinessException.invalid("请在创建员工账号时导入合同，合同管理仅用于维护已有合同。");
    }

    @PostMapping(value = "/crm/contracts/with-attachment", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> createWithAttachment(@Valid @RequestPart("contract") Contracts.EmploymentContract input,
            @RequestPart("file") MultipartFile file) {
        identities.current().admin();
        throw com.pandora6ix.backend.api.BusinessException.invalid("请在创建员工账号时导入合同，合同管理仅用于维护已有合同。");
    }

    @PostMapping(value = "/admin/users/with-contract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> createUserWithContract(@Valid @RequestPart("user") Contracts.UserCreate user,
            @Valid @RequestPart("contract") Contracts.EmploymentContract input, @RequestPart("file") MultipartFile file) {
        return contracts.createUserWithContract(identities.current(), user, input, file);
    }

    @PutMapping("/crm/contracts/{id}")
    public Map<String,Object> update(@PathVariable String id, @Valid @RequestBody Contracts.EmploymentContract input) {
        return contracts.save(identities.current(), id, input);
    }

    @PutMapping(value = "/crm/contracts/{id}/attachment", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String,Object> upload(@PathVariable String id, @RequestParam long version, @RequestParam MultipartFile file) {
        return contracts.upload(identities.current(), id, version, file);
    }

    @GetMapping("/crm/contracts/{id}/attachment")
    public ResponseEntity<byte[]> download(@PathVariable String id) {
        return pdf(contracts.download(identities.current(), id));
    }

    @GetMapping("/employment-contracts/people")
    public List<CrmContracts.DirectoryMember> mobileDirectory() {
        return contracts.mobileDirectory(identities.current());
    }

    @GetMapping("/employment-contracts/people/{id}")
    public List<CrmContracts.MobileContract> mobileContracts(@PathVariable String id) {
        return contracts.mobileContracts(identities.current(), id);
    }

    @GetMapping("/employment-contracts/{id}/attachment")
    public ResponseEntity<byte[]> mobileDownload(@PathVariable String id) {
        return pdf(contracts.mobileDownload(identities.current(), id));
    }

    @GetMapping("/employment-contracts/{id}/word-preview")
    public ResponseEntity<Object> mobileWordPreview(@PathVariable String id) {
        var attachment=contracts.mobileDownload(identities.current(),id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .body(Map.of("html",ContractDocuments.wordHtml(attachment.bytes())));
    }

    private ResponseEntity<byte[]> pdf(CrmContracts.Download attachment) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .contentType(MediaType.parseMediaType(ContractDocuments.mediaType(attachment.bytes())))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(attachment.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(attachment.bytes());
    }
}
