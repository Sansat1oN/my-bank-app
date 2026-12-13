import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method POST()
        url '/internal/accounts/cash'
        headers {
            contentType(applicationJson())
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer cash-token'))
        }
        body(login: 'andrey', action: 'WITHDRAW', amount: 100.01)
    }
    response {
        status 409
    }
}
