import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method PUT()
        url '/api/accounts/me'
        headers {
            contentType(applicationJson())
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer front-ui-token'))
        }
        body(lastName: 'Де Вега', firstName: 'Анна Мария', birthDate: '1997-05-02')
    }
    response {
        status 200
        headers {
            contentType(applicationJson())
        }
        body(login: 'andrey', firstName: 'Анна Мария', lastName: 'Де Вега', birthDate: '1997-05-02', balance: 100.00)
    }
}
