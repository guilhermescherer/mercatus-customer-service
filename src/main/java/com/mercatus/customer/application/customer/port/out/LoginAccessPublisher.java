package com.mercatus.customer.application.customer.port.out;

public interface LoginAccessPublisher {

    void disableLogin(String identitySubject);

    void enableLogin(String identitySubject);
}
