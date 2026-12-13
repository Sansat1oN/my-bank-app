import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method GET()
        url '/api/accounts/me'
        headers {
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer front-ui-token'))
        }
    }
    response {
        status 200
        headers {
            contentType(applicationJson())
        }
        body(login: 'andrey', firstName: 'Андрей', lastName: 'Петров', birthDate: '2001-01-01', balance: 100.00)
    }
}
