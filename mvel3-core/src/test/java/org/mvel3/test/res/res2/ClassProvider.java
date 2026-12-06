package org.mvel3.test.res.res2;

import org.mvel3.test.res.res2.PrivateClass;

public class ClassProvider {
  public PublicClass getPrivate() {
    return new PrivateClass();
  }

  public PublicClass getPublic() {
    return new PublicClass();
  }
}
