import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method POST()
        url '/internal/notifications'
        headers {
            contentType(applicationJson())
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer accounts-token'))
        }
        body(login: 'andrey', message: value(consumer(regex('.+')), producer('Данные профиля обновлены')))
    }
    response {
        status 204
    }
}
