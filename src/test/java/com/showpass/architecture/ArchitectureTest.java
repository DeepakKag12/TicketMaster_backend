package com.showpass.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.transaction.annotation.Transactional;

/** Enforces hexagonal architecture boundaries and transaction placement rules. */
@AnalyzeClasses(
    packages = "com.showpass",
    importOptions = {ImportOption.DoNotIncludeTests.class})
public class ArchitectureTest {

  @ArchTest
  static final ArchRule domainMustNotDependOnOuterLayers =
      noClasses()
          .that()
          .resideInAPackage("..domain..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "..application..",
              "..infrastructure..",
              "..interfaces..",
              "org.springframework..",
              "jakarta.persistence..");

  @ArchTest
  static final ArchRule applicationMustNotDependOnInterfacesOrInfrastructure =
      noClasses()
          .that()
          .resideInAPackage("..application..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..interfaces..", "..infrastructure..");

  @ArchTest
  static final ArchRule interfacesMustNotDependOnPersistence =
      noClasses()
          .that()
          .resideInAPackage("..interfaces..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..infrastructure.persistence..");

  @ArchTest
  static final ArchRule controllersMustNeverBeTransactional =
      noMethods()
          .that()
          .areDeclaredInClassesThat()
          .resideInAPackage("..interfaces.rest..")
          .should()
          .beAnnotatedWith(Transactional.class);
}
