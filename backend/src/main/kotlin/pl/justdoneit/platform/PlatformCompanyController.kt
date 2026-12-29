package pl.justdoneit.platform

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.user.ResetPasswordResponse
import java.util.UUID

@RestController
@RequestMapping("/api/v1/platform/companies")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Platform Companies", description = "SUPER_ADMIN SaaS tenant management")
class PlatformCompanyController(
    private val platformCompanyService: PlatformCompanyService
) {
    @GetMapping
    @Operation(summary = "List companies with usage statistics, filtering, search, and pagination")
    fun listCompanies(
        @RequestParam(required = false) isActive: Boolean?,
        @Parameter(description = "Case-insensitive search by company name or slug (max 100 chars)")
        @RequestParam(required = false) search: String?,
        @Parameter(description = "Zero-based page index (default 0)")
        @RequestParam(required = false) page: Int?,
        @Parameter(description = "Page size between 1 and 100 (default 20)")
        @RequestParam(required = false) size: Int?,
        @Parameter(description = "Sort format 'field,asc|desc'. Allowed fields: createdAt, updatedAt, name, slug, isActive (default createdAt,desc)")
        @RequestParam(required = false) sort: String?
    ): PageResponse<CompanyResponse> = platformCompanyService.listCompanies(
        isActive = isActive,
        search = search,
        page = page,
        size = size,
        sort = sort
    )

    @GetMapping("/{companyId}")
    @Operation(summary = "Get a single company with usage statistics")
    fun getCompany(@PathVariable companyId: UUID): CompanyResponse =
        platformCompanyService.getCompany(companyId)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new company together with its initial ADMIN user")
    fun createCompany(@Valid @RequestBody request: CreateCompanyRequest): CreateCompanyResponse =
        platformCompanyService.createCompany(request)

    @PatchMapping("/{companyId}")
    @Operation(summary = "Update company name, limits, or active status (suspending immediately cuts off sessions)")
    fun updateCompany(
        @PathVariable companyId: UUID,
        @Valid @RequestBody request: UpdateCompanyRequest
    ): CompanyResponse = platformCompanyService.updateCompany(companyId, request)

    @PostMapping("/{companyId}/admins/{userId}/reset-password")
    @Operation(summary = "Emergency password reset for a company ADMIN user")
    fun resetCompanyAdminPassword(
        @PathVariable companyId: UUID,
        @PathVariable userId: UUID
    ): ResetPasswordResponse = platformCompanyService.resetCompanyAdminPassword(companyId, userId)
}
