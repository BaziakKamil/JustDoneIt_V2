package pl.justdoneit.shared

import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload
import kotlin.reflect.KClass

@Target(AnnotationTarget.FIELD, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [MaxUtf8BytesValidator::class])
annotation class MaxUtf8Bytes(
    val value: Int,
    val message: String = "Value exceeds maximum UTF-8 byte length",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = []
)

class MaxUtf8BytesValidator : ConstraintValidator<MaxUtf8Bytes, String> {
    private var maxBytes: Int = 0

    override fun initialize(constraintAnnotation: MaxUtf8Bytes) {
        maxBytes = constraintAnnotation.value
    }

    override fun isValid(value: String?, context: ConstraintValidatorContext): Boolean {
        if (value == null) return true
        return value.toByteArray(Charsets.UTF_8).size <= maxBytes
    }
}
