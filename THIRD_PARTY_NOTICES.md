# Third-party notices — GTM API

GTM API is distributed under the [MIT License](LICENSE). It depends on
third-party software, which is distributed under its own license. This file
lists the components that end up in the runtime artifact (`compile` and
`runtime` Maven scopes). Test-only dependencies such as H2, JUnit and Mockito
are excluded.

- Generated: 2026-12-21 from `pom.xml` at Spring Boot 4.2.0 (`GTM-OSS-001`).
- Components: 136. Licenses are listed as the upstream POMs declare them.
  Upstream license texts are bundled inside each JAR (`META-INF/`) and
  available from the linked project pages.
- This inventory is informational and is not legal advice.

## License families

| Family | Notes for GTM |
|---|---|
| Apache-2.0 | Most of the stack (Spring, Hibernate, Jackson, Flyway, Springdoc, JJWT, Nimbus). Keep the upstream `NOTICE` files when redistributing JARs. |
| MIT, BSD-2-Clause, BSD-3-Clause, CC0 | SLF4J, Lombok (compile-time only, `optional`), ANTLR, ASM, HdrHistogram. Permissive. |
| EPL-2.0 / EDL-1.0 | Jakarta EE APIs, JAXB, Angus Mail/Activation and AspectJ. They are used unmodified as libraries, so EPL-2.0 does not extend to GTM's code. |
| EPL-2.0 **or** LGPL-2.1-only | Logback (dual-licensed, used under EPL-2.0) is used unmodified as a library. |
| GPL-2.0 with Classpath Exception (as an alternative) | Some Jakarta APIs are also offered under GPL2+CPE; GTM uses them under EPL-2.0/EDL-1.0. |
| GPL-2.0 with Universal FOSS Exception 1.0 | `com.mysql:mysql-connector-j`. The FOSS Exception allows distributing it together with software under OSI-approved licenses such as MIT. If you build a proprietary product on top of GTM, review the connector's licensing (or use a different JDBC driver). |

No dependency in this list is incompatible with distributing GTM's source code
under MIT.

## Container images

The `Dockerfile` builds on `maven:3.10.3-eclipse-temurin-21` and runs on
`eclipse-temurin:21-jre` (OpenJDK, GPL-2.0 with Classpath Exception, plus the
licenses of the Ubuntu base packages). GTM does not publish container images
at the moment. Anyone who distributes an image is responsible for the notices
of its base layers.

## Regenerating this list

```powershell
.\mvnw.cmd -B org.codehaus.mojo:license-maven-plugin:2.4.0:add-third-party `
  "-Dlicense.excludedScopes=test,provided,system" `
  "-Dlicense.outputDirectory=target/third-party"
# Result: target/third-party/THIRD-PARTY.txt
```

Update this file when dependencies change in a way that adds a new license
family. Dependabot version bumps within the same family do not require it.

## Components

| Component | Version | Declared license |
|---|---|---|
| [ch.qos.logback:logback-classic](http://logback.qos.ch/logback-classic) | 1.6.6 | EPL-2.0 / LGPL-2.1-only |
| [ch.qos.logback:logback-core](http://logback.qos.ch/logback-core) | 1.6.6 | EPL-2.0 / LGPL-2.1-only |
| [com.fasterxml:classmate](https://github.com/FasterXML/java-classmate) | 1.8.0 | Apache License, Version 2.0 |
| [com.fasterxml.jackson.core:jackson-annotations](https://github.com/FasterXML/jackson) | 2.21 | The Apache Software License, Version 2.0 |
| [com.fasterxml.jackson.core:jackson-core](https://github.com/FasterXML/jackson-core) | 2.21.8 | The Apache Software License, Version 2.0 |
| [com.fasterxml.jackson.core:jackson-databind](https://github.com/FasterXML/jackson) | 2.21.8 | The Apache Software License, Version 2.0 |
| [com.github.stephenc.jcip:jcip-annotations](http://stephenc.github.com/jcip-annotations) | 1.0-1 | Apache License, Version 2.0 |
| [com.mysql:mysql-connector-j](http://dev.mysql.com/doc/connector-j/en/) | 26.10.0 | The GNU General Public License, v2 with Universal FOSS Exception, v1.0 |
| [com.nimbusds:content-type](https://bitbucket.org/connect2id/nimbus-content-type) | 2.3 | The Apache Software License, Version 2.0 |
| [com.nimbusds:lang-tag](https://bitbucket.org/connect2id/nimbus-language-tags) | 1.7 | The Apache Software License, Version 2.0 |
| [com.nimbusds:nimbus-jose-jwt](https://bitbucket.org/connect2id/nimbus-jose-jwt) | 10.11.1 | The Apache Software License, Version 2.0 |
| [com.nimbusds:oauth2-oidc-sdk](https://bitbucket.org/connect2id/oauth-2.0-sdk-with-openid-connect-extensions) | 11.38.2 | Apache License, version 2.0 |
| [com.sun.istack:istack-commons-runtime](https://projects.eclipse.org/projects/ee4j/istack-commons/istack-commons-runtime) | 4.1.2 | Eclipse Distribution License - v 1.0 |
| [com.zaxxer:HikariCP](https://github.com/brettwooldridge/HikariCP) | 7.1.0 | The Apache Software License, Version 2.0 |
| [commons-logging:commons-logging](https://commons.apache.org/proper/commons-logging/) | 1.4.0 | Apache-2.0 |
| [io.jsonwebtoken:jjwt-api](https://github.com/jwtk/jjwt/jjwt-api) | 0.13.0 | Apache-2.0 |
| [io.jsonwebtoken:jjwt-impl](https://github.com/jwtk/jjwt/jjwt-impl) | 0.13.0 | Apache-2.0 |
| [io.jsonwebtoken:jjwt-jackson](https://github.com/jwtk/jjwt/jjwt-jackson) | 0.13.0 | Apache-2.0 |
| [io.micrometer:micrometer-commons](https://github.com/micrometer-metrics/micrometer) | 1.18.0 | The Apache Software License, Version 2.0 |
| [io.micrometer:micrometer-core](https://github.com/micrometer-metrics/micrometer) | 1.18.0 | The Apache Software License, Version 2.0 |
| [io.micrometer:micrometer-jakarta9](https://github.com/micrometer-metrics/micrometer) | 1.18.0 | The Apache Software License, Version 2.0 |
| [io.micrometer:micrometer-observation](https://github.com/micrometer-metrics/micrometer) | 1.18.0 | The Apache Software License, Version 2.0 |
| [io.swagger.core.v3:swagger-annotations](https://github.com/swagger-api/swagger-core/modules/swagger-annotations) | 3.0.0 | Apache License 2.0 |
| [io.swagger.core.v3:swagger-core](https://github.com/swagger-api/swagger-core/modules/swagger-core) | 3.0.0 | Apache License 2.0 |
| [io.swagger.core.v3:swagger-models](https://github.com/swagger-api/swagger-core/modules/swagger-models) | 3.0.0 | Apache License 2.0 |
| [jakarta.activation:jakarta.activation-api](https://github.com/jakartaee/jaf-api) | 2.1.4 | EDL 1.0 |
| [jakarta.annotation:jakarta.annotation-api](https://projects.eclipse.org/projects/ee4j.ca) | 3.0.0 | EPL 2.0 / GPL2 w/ CPE |
| [jakarta.inject:jakarta.inject-api](https://github.com/eclipse-ee4j/injection-api) | 2.0.1 | The Apache Software License, Version 2.0 |
| [jakarta.mail:jakarta.mail-api](https://projects.eclipse.org/projects/ee4j/jakarta.mail-api) | 2.1.5 | EDL 1.0 / EPL 2.0 / GPL2 w/ CPE |
| [jakarta.persistence:jakarta.persistence-api](https://github.com/jakartaee/persistence) | 3.2.0 | Eclipse Distribution License v. 1.0 / Eclipse Public License v. 2.0 |
| [jakarta.transaction:jakarta.transaction-api](https://projects.eclipse.org/projects/ee4j.jta) | 2.0.1 | EPL 2.0 / GPL2 w/ CPE |
| [jakarta.validation:jakarta.validation-api](https://beanvalidation.org) | 3.1.1 | Apache License 2.0 |
| [jakarta.xml.bind:jakarta.xml.bind-api](https://github.com/jakartaee/jaxb-api/jakarta.xml.bind-api) | 4.0.5 | Eclipse Distribution License - v 1.0 |
| [net.bytebuddy:byte-buddy](https://bytebuddy.net/byte-buddy) | 1.18.17 | Apache License, Version 2.0 |
| [net.minidev:accessors-smart](https://urielch.github.io/) | 2.6.1 | The Apache Software License, Version 2.0 |
| [net.minidev:json-smart](https://urielch.github.io/) | 2.6.1 | The Apache Software License, Version 2.0 |
| [org.antlr:antlr4-runtime](https://www.antlr.org/antlr4-runtime/) | 4.13.2 | BSD-3-Clause |
| [org.apache.commons:commons-lang3](https://commons.apache.org/proper/commons-lang/) | 3.21.0 | Apache-2.0 |
| [org.apache.logging.log4j:log4j-api](https://logging.apache.org/log4j/2.x/) | 2.26.1 | Apache-2.0 |
| [org.apache.logging.log4j:log4j-to-slf4j](https://logging.apache.org/log4j/2.x/) | 2.26.1 | Apache-2.0 |
| [org.apache.tomcat.embed:tomcat-embed-core](https://tomcat.apache.org/) | 11.0.27 | Apache License, Version 2.0 |
| [org.apache.tomcat.embed:tomcat-embed-el](https://tomcat.apache.org/) | 11.0.27 | Apache License, Version 2.0 |
| [org.apache.tomcat.embed:tomcat-embed-websocket](https://tomcat.apache.org/) | 11.0.27 | Apache License, Version 2.0 |
| [org.aspectj:aspectjweaver](https://www.eclipse.org/aspectj/) | 1.9.27 | Eclipse Public License - v 2.0 |
| [org.eclipse.angus:angus-activation](https://github.com/eclipse-ee4j/angus-activation/angus-activation) | 2.0.3 | EDL 1.0 |
| [org.eclipse.angus:angus-mail](http://eclipse-ee4j.github.io/angus-mail/angus-mail) | 2.0.5 | EDL 1.0 / EPL 2.0 / GPL2 w/ CPE |
| [org.flywaydb:flyway-core](https://flywaydb.org/flyway-core) | 12.11.0 | Apache License, Version 2.0 |
| [org.flywaydb:flyway-mysql](https://flywaydb.org/flyway-mysql) | 12.11.0 | Apache License, Version 2.0 |
| [org.glassfish.jaxb:jaxb-core](https://eclipse-ee4j.github.io/jaxb-ri/) | 4.0.9 | Eclipse Distribution License - v 1.0 |
| [org.glassfish.jaxb:jaxb-runtime](https://eclipse-ee4j.github.io/jaxb-ri/) | 4.0.9 | Eclipse Distribution License - v 1.0 |
| [org.glassfish.jaxb:txw2](https://eclipse-ee4j.github.io/jaxb-ri/) | 4.0.9 | Eclipse Distribution License - v 1.0 |
| [org.hdrhistogram:HdrHistogram](http://hdrhistogram.github.io/HdrHistogram/) | 2.2.2 | BSD-2-Clause / Public Domain, per Creative Commons CC0 |
| [org.hibernate.models:hibernate-models](https://github.com/hibernate/hibernate-models) | 1.1.2 | Apache License Version 2.0 |
| [org.hibernate.orm:hibernate-core](https://hibernate.org/orm) | 7.4.15.Final | Apache License, Version 2.0 |
| [org.hibernate.validator:hibernate-validator](https://hibernate.org/validator) | 9.1.6.Final | Apache License 2.0 |
| [org.jboss.logging:jboss-logging](https://www.jboss.org) | 3.6.3.Final | Apache License 2.0 |
| [org.jspecify:jspecify](https://jspecify.dev/) | 1.0.1 | The Apache License, Version 2.0 |
| [org.ow2.asm:asm](http://asm.ow2.io/) | 9.11.1 | BSD-3-Clause |
| [org.projectlombok:lombok](https://projectlombok.org) | 1.18.48 | The MIT License |
| [org.slf4j:jul-to-slf4j](http://www.slf4j.org) | 2.0.20 | MIT |
| [org.slf4j:slf4j-api](http://www.slf4j.org) | 2.0.20 | MIT |
| [org.snakeyaml:snakeyaml-engine](https://bitbucket.org/snakeyaml/snakeyaml-engine) | 3.0.1 | Apache License, Version 2.0 |
| [org.springdoc:springdoc-openapi-starter-common](https://springdoc.org/springdoc-openapi-starter-common/) | 3.3.0 | The Apache License, Version 2.0 |
| [org.springdoc:springdoc-openapi-starter-webmvc-api](https://springdoc.org/springdoc-openapi-starter-webmvc-api/) | 3.3.0 | The Apache License, Version 2.0 |
| [org.springdoc:springdoc-openapi-starter-webmvc-ui](https://springdoc.org/springdoc-openapi-starter-webmvc-ui/) | 3.3.0 | The Apache License, Version 2.0 |
| [org.springframework:spring-aop](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-aspects](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-beans](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-context](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-context-support](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-core](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-expression](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-jdbc](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-orm](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-tx](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-web](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework:spring-webmvc](https://github.com/spring-projects/spring-framework) | 7.1.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-actuator](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-actuator-autoconfigure](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-autoconfigure](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-data-commons](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-data-jpa](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-flyway](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-health](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-hibernate](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-http-converter](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-jackson](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-jdbc](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-jpa](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-mail](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-micrometer-metrics](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-micrometer-observation](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-persistence](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-security](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-security-oauth2-client](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-security-oauth2-resource-server](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-servlet](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-sql](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-actuator](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-data-jpa](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-flyway](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-jackson](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-jdbc](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-logging](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-mail](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-micrometer-metrics](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-oauth2-client](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-oauth2-resource-server](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-security](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-tomcat](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-tomcat-runtime](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-validation](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-starter-web](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-tomcat](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-transaction](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-validation](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-web-server](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.boot:spring-boot-webmvc](https://spring.io/projects/spring-boot) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.data:spring-data-commons](https://spring.io/projects/spring-data) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.data:spring-data-jpa](https://projects.spring.io/spring-data-jpa) | 4.2.0 | Apache License, Version 2.0 |
| [org.springframework.security:spring-security-config](https://spring.io/projects/spring-security) | 7.2.0 | Apache License, Version 2.0 |
| [org.springframework.security:spring-security-core](https://spring.io/projects/spring-security) | 7.2.0 | Apache License, Version 2.0 |
| [org.springframework.security:spring-security-crypto](https://spring.io/projects/spring-security) | 7.2.0 | Apache License, Version 2.0 |
| [org.springframework.security:spring-security-oauth2-client](https://spring.io/projects/spring-security) | 7.2.0 | Apache License, Version 2.0 |
| [org.springframework.security:spring-security-oauth2-core](https://spring.io/projects/spring-security) | 7.2.0 | Apache License, Version 2.0 |
| [org.springframework.security:spring-security-oauth2-jose](https://spring.io/projects/spring-security) | 7.2.0 | Apache License, Version 2.0 |
| [org.springframework.security:spring-security-oauth2-resource-server](https://spring.io/projects/spring-security) | 7.2.0 | Apache License, Version 2.0 |
| [org.springframework.security:spring-security-web](https://spring.io/projects/spring-security) | 7.2.0 | Apache License, Version 2.0 |
| [org.webjars:swagger-ui](https://www.webjars.org) | 5.36.0 | Apache-2.0 |
| [org.webjars:webjars-locator-lite](https://webjars.org) | 1.1.5 | MIT |
| [org.yaml:snakeyaml](https://codeberg.org/snakeyaml/snakeyaml) | 2.7 | Apache License, Version 2.0 |
| [tools.jackson.core:jackson-core](https://github.com/FasterXML/jackson-core) | 3.1.8 | The Apache Software License, Version 2.0 |
| [tools.jackson.core:jackson-databind](https://github.com/FasterXML/jackson) | 3.1.8 | The Apache Software License, Version 2.0 |
| [tools.jackson.dataformat:jackson-dataformat-yaml](https://github.com/FasterXML/jackson-dataformats-text) | 3.1.8 | The Apache Software License, Version 2.0 |
