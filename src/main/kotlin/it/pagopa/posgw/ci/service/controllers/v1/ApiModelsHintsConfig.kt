package it.pagopa.posgw.ci.service.controllers.v1

import org.springframework.aot.hint.MemberCategory
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.RuntimeHintsRegistrar
import org.springframework.aot.hint.TypeReference
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.ImportRuntimeHints
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.core.type.classreading.CachingMetadataReaderFactory

@Configuration @ImportRuntimeHints(ApiModelsHintsConfig::class) class ControllerDtoReflectionHint

// Spring AOT only registers the types it finds in the controller signatures. The subtypes of the
// sealed navGenerationDetails are only named in Jackson's @JsonSubTypes and are resolved at runtime
// through Kotlin reflection, so every generated model needs an explicit reflection hint.
// The psp-service client models are not in any controller signature at all
class ApiModelsHintsConfig : RuntimeHintsRegistrar {

    override fun registerHints(hints: RuntimeHints, classLoader: ClassLoader?) {
        val resolver = PathMatchingResourcePatternResolver(classLoader)
        val metadataReaderFactory = CachingMetadataReaderFactory(resolver)
        MODEL_PACKAGES.forEach { modelPackage ->
            val resources =
                resolver.getResources("classpath*:${modelPackage.replace('.', '/')}/**/*.class")
            // fail the build rather than ship a native image that breaks on the first read
            check(resources.isNotEmpty()) { "No classes found in $modelPackage" }

            resources
                .map { metadataReaderFactory.getMetadataReader(it).classMetadata }
                .forEach {
                    hints
                        .reflection()
                        .registerType(TypeReference.of(it.className), *MEMBER_CATEGORIES)
                }
        }
    }

    companion object {
        val MODEL_PACKAGES =
            listOf(
                "it.pagopa.generated.posgw.ci.service.v1.model",
                "it.pagopa.generated.posgw.pspservice.model",
                "it.pagopa.generated.posgw.transactionhandler.v1.dto",
            )

        private val MEMBER_CATEGORIES =
            arrayOf(
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_DECLARED_METHODS,
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.ACCESS_DECLARED_FIELDS)
    }
}
