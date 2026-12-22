"""Fail if an executable Spring Boot JAR lacks its production configuration."""
import sys
import zipfile
from pathlib import Path


def validate(jar: Path) -> bool:
    with zipfile.ZipFile(jar) as archive:
        return "BOOT-INF/classes/application-prod.properties" in archive.namelist()


if __name__ == "__main__":
    if len(sys.argv) != 2 or not validate(Path(sys.argv[1])):
        sys.exit("Production profile missing from executable JAR")
    print("Production profile present in executable JAR")
