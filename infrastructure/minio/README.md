# Local object store

The foundation pins the image digest available on the development machine. The verification script uses the bundled mc client to create the foundation bucket and verify a temporary object. Credentials stay inside the container. No object console or storage API is published to the host. Production needs per-service policies and separate credentials.
