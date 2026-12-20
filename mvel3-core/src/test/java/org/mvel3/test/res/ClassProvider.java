package org.mvel3.test.res;


public class ClassProvider {
  public PublicClass getPrivate() {
    return new PrivateClass();
  }

  public PublicClass getPublic() {
    return new PublicClass();
  }
}
